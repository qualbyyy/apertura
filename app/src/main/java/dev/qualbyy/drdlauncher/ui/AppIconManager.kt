package dev.qualbyy.drdlauncher.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import android.widget.TextView
import androidx.core.graphics.PathParser
import dev.qualbyy.drdlauncher.data.AppEntry
import dev.qualbyy.drdlauncher.data.AppIconMode
import dev.qualbyy.drdlauncher.data.AppIconOverrideMode
import dev.qualbyy.drdlauncher.data.AppIconPosition
import dev.qualbyy.drdlauncher.data.AppRepository
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.OnlineIconPack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Unified app icon loader & renderer:
 * - ORIGINAL: native launcher icon
 * - MONOCHROME_NATIVE: Android 13+ AdaptiveIconDrawable.monochrome (+ optional fallback to MONOCHROME_FORCED)
 * - MONOCHROME_FORCED: extracts foreground / luminance silhouette and tints to accent or ink
 * - ONLINE_PACK: indexes Arcticons / Lawnicons appfilter.xml via jsDelivr and renders cached SVG paths natively
 * - CUSTOM: per-app user imported PNG/JPG icon
 */
class AppIconManager(
    context: Context,
    private val store: LauncherStore,
    private val appRepo: AppRepository
) {
    private val appContext = context.applicationContext
    private val memCache = LruCache<String, Drawable>(180)
    private val indexCache = ConcurrentHashMap<OnlineIconPack, Map<String, String>>()
    private val downloadPermits = Semaphore(4)
    private val inFlightLocks = ConcurrentHashMap<String, Any>()
    @Volatile
    private var cachedOverrides: Map<String, dev.qualbyy.drdlauncher.data.AppIconOverride>? = null
    private val iconCacheDir = File(appContext.filesDir, "icon_cache").apply { mkdirs() }

    fun invalidateCache() {
        memCache.evictAll()
        cachedOverrides = null
    }

    fun getIndexedCount(pack: OnlineIconPack): Int = loadOnlineIndex(pack).size

    fun getCachedIndexedCount(pack: OnlineIconPack): Int? = indexCache[pack]?.size

    fun attachIcon(
        tv: TextView,
        app: AppEntry,
        appearance: AppearanceConfig,
        tintColor: Int,
        scope: CoroutineScope,
        sizeDp: Int = 22
    ) {
        val pos = appearance.appIconPosition
        if (pos == AppIconPosition.OFF) {
            tv.setCompoundDrawablesRelative(null, null, null, null)
            return
        }
        val sizePx = Ds.dp(tv.context, sizeDp)
        val padPx = Ds.dp(tv.context, 10)
        val tagKey = "${app.key}:${appearance.appIconMode}:${appearance.appIconOnlinePack}:${appearance.appIconNativeFallbackForced}:${appearance.appIconForceAllMono}:$tintColor:$pos:$sizePx"
        tv.tag = tagKey

        val cached = memCache.get(tagKey)
        if (cached != null) {
            applyCompound(tv, cached, pos, sizePx, padPx)
            return
        }

        // Clear stale icon while async load runs (avoids RecyclerView ghosting)
        tv.setCompoundDrawablesRelative(null, null, null, null)
        scope.launch {
            val drawable = withContext(Dispatchers.IO) {
                resolveIconDrawable(app, appearance, tintColor, sizePx)
            }
            if (drawable != null) {
                memCache.put(tagKey, drawable)
                if (tv.tag == tagKey) {
                    applyCompound(tv, drawable, pos, sizePx, padPx)
                }
            }
        }
    }

    private fun applyCompound(tv: TextView, drawable: Drawable, pos: AppIconPosition, sizePx: Int, padPx: Int) {
        val copy = drawable.constantState?.newDrawable(tv.resources)?.mutate() ?: drawable.mutate()
        copy.setBounds(0, 0, sizePx, sizePx)
        tv.compoundDrawablePadding = padPx
        when (pos) {
            AppIconPosition.LEFT -> tv.setCompoundDrawablesRelative(copy, null, null, null)
            AppIconPosition.RIGHT -> tv.setCompoundDrawablesRelative(null, null, copy, null)
            AppIconPosition.OFF -> tv.setCompoundDrawablesRelative(null, null, null, null)
        }
    }

    private fun resolveIconDrawable(
        app: AppEntry,
        appearance: AppearanceConfig,
        tintColor: Int,
        sizePx: Int
    ): Drawable? {
        val overrides = cachedOverrides ?: store.getAppIconOverrides().also { cachedOverrides = it }
        val override = overrides[app.key] ?: overrides[app.packageName]

        if (override?.mode == AppIconOverrideMode.CUSTOM && override.customPath.isNotBlank()) {
            val f = File(override.customPath)
            if (f.exists()) {
                val bmp = runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
                if (bmp != null) return BitmapDrawable(appContext.resources, bmp)
            }
        }

        val forceMonoOverride = override?.mode == AppIconOverrideMode.MONOCHROME_FORCED
        val effectiveMode = when (override?.mode) {
            AppIconOverrideMode.ORIGINAL -> AppIconMode.ORIGINAL
            AppIconOverrideMode.MONOCHROME, AppIconOverrideMode.MONOCHROME_FORCED -> AppIconMode.MONOCHROME
            AppIconOverrideMode.ONLINE_PACK -> AppIconMode.ONLINE_PACK
            else -> appearance.appIconMode
        }

        return when (effectiveMode) {
            AppIconMode.ORIGINAL -> loadBaseIcon(app)
            AppIconMode.MONOCHROME -> {
                if (forceMonoOverride || appearance.appIconForceAllMono) {
                    val base = loadBaseIcon(app) ?: return null
                    renderForcedMonochrome(base, tintColor, sizePx)
                } else {
                    resolveNativeMono(app, appearance, tintColor, sizePx)
                }
            }
            AppIconMode.ONLINE_PACK -> {
                resolveOnlinePackIcon(app.packageName, appearance.appIconOnlinePack, tintColor, sizePx)
                    ?: if (appearance.appIconForceAllMono) {
                        loadBaseIcon(app)?.let { renderForcedMonochrome(it, tintColor, sizePx) }
                    } else {
                        resolveNativeMono(app, appearance, tintColor, sizePx)
                    }
            }
        }
    }

    private fun loadBaseIcon(app: AppEntry): Drawable? =
        appRepo.loadActivityIcon(app.packageName, app.activityName, app.userSerial)

    private fun resolveNativeMono(
        app: AppEntry,
        appearance: AppearanceConfig,
        tintColor: Int,
        sizePx: Int
    ): Drawable? {
        val base = loadBaseIcon(app) ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && base is AdaptiveIconDrawable) {
            val mono = base.monochrome
            if (mono != null) {
                val rendered = renderAdaptiveLayer(mono, tintColor, sizePx)
                if (rendered != null) return rendered
            }
        }
        return if (appearance.appIconNativeFallbackForced) {
            renderForcedMonochrome(base, tintColor, sizePx)
        } else {
            base
        }
    }

    private fun renderAdaptiveLayer(layer: Drawable, tintColor: Int, sizePx: Int): Drawable? = runCatching {
        val dim = max(sizePx, 96)
        val bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val copy = layer.mutate()
        copy.setBounds(0, 0, dim, dim)
        copy.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
        copy.draw(canvas)
        val trimmed = trimAndCenterGlyph(bmp, dim)
        if (trimmed !== bmp) bmp.recycle()
        BitmapDrawable(appContext.resources, trimmed)
    }.getOrNull()

    /**
     * Converts any app icon into a crisp monochrome glyph tinted with [tintColor]:
     * - Extracts foreground from AdaptiveIconDrawable when available.
     * - Detects solid/gradient-filled icons (>72% opaque) and extracts the inner logo silhouette
     *   by color/luminance distance from the perimeter background (prevents solid squares).
     * - Auto-trims empty margins and scales the glyph to ~84% so small icons (e.g. Reddit) match normal size.
     */
    private fun renderForcedMonochrome(source: Drawable, tintColor: Int, sizePx: Int): Drawable {
        val dim = max(sizePx, 96)
        val bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (source is AdaptiveIconDrawable && source.foreground != null) {
            val fg = source.foreground.mutate()
            fg.setBounds(0, 0, dim, dim)
            fg.draw(canvas)
        } else {
            val copy = source.mutate()
            copy.setBounds(0, 0, dim, dim)
            copy.draw(canvas)
        }

        val pixels = IntArray(dim * dim)
        bmp.getPixels(pixels, 0, dim, 0, 0, dim, dim)

        // Check how much of the canvas is opaque (solid tile / gradient background vs transparent cutout)
        var opaqueCount = 0
        for (px in pixels) {
            if (((px ushr 24) and 0xFF) > 200) opaqueCount++
        }
        val opaqueRatio = opaqueCount.toFloat() / pixels.size.toFloat()

        val tintRgb = tintColor and 0x00FFFFFF
        if (opaqueRatio > 0.72f) {
            // Compute average perimeter color (2px border) to separate background from foreground symbol
            var sumR = 0L
            var sumG = 0L
            var sumB = 0L
            var cnt = 0L
            for (y in 0 until dim) {
                for (x in 0 until dim) {
                    if (x < 3 || x >= dim - 3 || y < 3 || y >= dim - 3) {
                        val px = pixels[y * dim + x]
                        if (((px ushr 24) and 0xFF) > 128) {
                            sumR += (px ushr 16) and 0xFF
                            sumG += (px ushr 8) and 0xFF
                            sumB += px and 0xFF
                            cnt++
                        }
                    }
                }
            }
            val bgR = if (cnt > 0) (sumR / cnt).toInt() else 0
            val bgG = if (cnt > 0) (sumG / cnt).toInt() else 0
            val bgB = if (cnt > 0) (sumB / cnt).toInt() else 0
            val bgColor = (0xFF shl 24) or (bgR shl 16) or (bgG shl 8) or bgB
            val bgLum = (0.299f * bgR + 0.587f * bgG + 0.114f * bgB)

            // Also sample max distance to adapt threshold for low-contrast icons
            var maxDist = 0
            for (px in pixels) {
                if (((px ushr 24) and 0xFF) > 128) {
                    val d = colorDist(px, bgColor)
                    if (d > maxDist) maxDist = d
                }
            }
            val lowThresh = (maxDist * 0.22f).toInt().coerceIn(18, 44)
            val span = (maxDist * 0.35f).toInt().coerceIn(28, 70)

            for (i in pixels.indices) {
                val px = pixels[i]
                val a = (px ushr 24) and 0xFF
                if (a < 24) {
                    pixels[i] = 0
                    continue
                }
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                val dist = max(colorDist(px, bgColor), abs(lum - bgLum).toInt())
                val outA = ((dist - lowThresh) * 255 / span).coerceIn(0, 255)
                pixels[i] = (outA shl 24) or tintRgb
            }
        } else {
            for (i in pixels.indices) {
                val px = pixels[i]
                val a = (px ushr 24) and 0xFF
                pixels[i] = if (a < 24) 0 else (a shl 24) or tintRgb
            }
        }
        bmp.setPixels(pixels, 0, dim, 0, 0, dim, dim)
        val trimmed = trimAndCenterGlyph(bmp, dim)
        if (trimmed !== bmp) bmp.recycle()
        return BitmapDrawable(appContext.resources, trimmed)
    }

    /** Auto-crops transparent padding around a monochrome glyph and centers it at ~84% scale. */
    private fun trimAndCenterGlyph(src: Bitmap, targetDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                if (((px[rowOff + x] ushr 24) and 0xFF) > 24) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return src
        val cropW = maxX - minX + 1
        val cropH = maxY - minY + 1
        val out = Bitmap.createBitmap(targetDim, targetDim, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val fitSize = targetDim * 0.84f
        val scale = min(fitSize / cropW.toFloat(), fitSize / cropH.toFloat())
        val dstW = cropW * scale
        val dstH = cropH * scale
        val dx = (targetDim - dstW) / 2f
        val dy = (targetDim - dstH) / 2f
        val srcRect = android.graphics.Rect(minX, minY, maxX + 1, maxY + 1)
        val dstRect = RectF(dx, dy, dx + dstW, dy + dstH)
        canvas.drawBitmap(src, srcRect, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun colorDist(c1: Int, c2: Int): Int {
        val dr = abs(((c1 ushr 16) and 0xFF) - ((c2 ushr 16) and 0xFF))
        val dg = abs(((c1 ushr 8) and 0xFF) - ((c2 ushr 8) and 0xFF))
        val db = abs((c1 and 0xFF) - (c2 and 0xFF))
        return (dr + dg + db) / 3
    }

    // --- Online Monochrome Icon Pack Indexing (Arcticons & Lawnicons) ---

    private fun indexFile(pack: OnlineIconPack): File =
        File(appContext.filesDir, "icon_index_${pack.name.lowercase()}.json")

    private fun loadOnlineIndex(pack: OnlineIconPack): Map<String, String> {
        indexCache[pack]?.let { return it }
        val f = indexFile(pack)
        if (!f.exists()) return emptyMap()
        val parsed = runCatching {
            val obj = JSONObject(f.readText())
            buildMap {
                obj.keys().forEach { k -> put(k, obj.optString(k, "")) }
            }
        }.getOrDefault(emptyMap())
        indexCache[pack] = parsed
        return parsed
    }

    suspend fun syncOnlineIndex(pack: OnlineIconPack): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val urls = when (pack) {
                OnlineIconPack.ARCTICONS -> listOf(
                    "https://cdn.jsdelivr.net/gh/Arcticons-Team/Arcticons@main/app/src/main/res/xml/appfilter.xml"
                )
                OnlineIconPack.LAWNICONS -> listOf(
                    "https://cdn.jsdelivr.net/gh/LawnchairLauncher/lawnicons@develop/app/assets/appfilter.xml",
                    "https://cdn.jsdelivr.net/gh/LawnchairLauncher/lawnicons@main/app/assets/appfilter.xml"
                )
            }
            var xml = ""
            var lastErr: Throwable? = null
            for (u in urls) {
                runCatching { httpGet(u, timeoutMs = 20_000) }
                    .onSuccess { if (it.isNotBlank()) xml = it }
                    .onFailure { lastErr = it }
                if (xml.isNotBlank()) break
            }
            if (xml.isBlank()) throw (lastErr ?: IllegalStateException("Не удалось загрузить индекс"))
            val map = parseAppFilterXml(xml)
            require(map.isNotEmpty()) { "Индекс пуст" }
            val json = JSONObject(map).toString()
            indexFile(pack).writeText(json)
            indexCache[pack] = map
            memCache.evictAll()
            map.size
        }
    }

    private fun resolveOnlinePackIcon(
        packageName: String,
        pack: OnlineIconPack,
        tintColor: Int,
        sizePx: Int
    ): Drawable? {
        val index = loadOnlineIndex(pack)
        val iconName = index[packageName] ?: return null
        val packDir = File(iconCacheDir, pack.name.lowercase()).apply { mkdirs() }
        val svgFile = File(packDir, "$iconName.svg")
        val lock = inFlightLocks.computeIfAbsent("${pack.name}:$iconName") { Any() }
        val svgText = synchronized(lock) {
            if (svgFile.exists() && svgFile.length() > 20L) {
                runCatching { svgFile.readText() }.getOrNull()
            } else {
                val urls = when (pack) {
                    OnlineIconPack.ARCTICONS -> listOf(
                        "https://cdn.jsdelivr.net/gh/Arcticons-Team/Arcticons@main/icons/white/$iconName.svg"
                    )
                    OnlineIconPack.LAWNICONS -> listOf(
                        "https://cdn.jsdelivr.net/gh/LawnchairLauncher/lawnicons@develop/svgs/$iconName.svg",
                        "https://cdn.jsdelivr.net/gh/LawnchairLauncher/lawnicons@main/svgs/$iconName.svg"
                    )
                }
                var downloaded: String? = null
                val acquired = runCatching { downloadPermits.acquire(); true }.getOrDefault(false)
                try {
                    for (u in urls) {
                        downloaded = runCatching { httpGet(u, timeoutMs = 8_000) }.getOrNull()
                        if (!downloaded.isNullOrBlank() && "<svg" in downloaded) break
                    }
                } finally {
                    if (acquired) downloadPermits.release()
                }
                if (!downloaded.isNullOrBlank() && "<svg" in downloaded) {
                    runCatching { svgFile.writeText(downloaded) }
                    downloaded
                } else null
            }
        } ?: return null

        val isStrokePack = pack == OnlineIconPack.ARCTICONS
        return renderSimpleSvgToDrawable(svgText, tintColor, max(sizePx, 72), isStrokePack)
    }

    private fun renderSimpleSvgToDrawable(
        svg: String,
        tintColor: Int,
        dim: Int,
        strokeBased: Boolean
    ): Drawable? = runCatching {
        val vbMatch = VIEWBOX_REGEX.find(svg)
        val vbX = vbMatch?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
        val vbY = vbMatch?.groupValues?.get(2)?.toFloatOrNull() ?: 0f
        val vbW = vbMatch?.groupValues?.get(3)?.toFloatOrNull()?.takeIf { it > 0f } ?: 48f
        val vbH = vbMatch?.groupValues?.get(4)?.toFloatOrNull()?.takeIf { it > 0f } ?: 48f

        val pathMatches = PATH_D_REGEX.findAll(svg).map { it.groupValues[1] }.toList()
        if (pathMatches.isEmpty()) return null

        val bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pad = dim * 0.08f
        val scale = min((dim - pad * 2f) / vbW, (dim - pad * 2f) / vbH)
        val tx = (dim - vbW * scale) / 2f - vbX * scale
        val ty = (dim - vbH * scale) / 2f - vbY * scale
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(tx, ty)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            if (strokeBased) {
                style = Paint.Style.STROKE
                strokeWidth = (dim * 0.055f).coerceAtLeast(2f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            } else {
                style = Paint.Style.FILL
            }
        }

        val combined = Path()
        for (d in pathMatches) {
            val p = runCatching { PathParser.createPathFromPathData(d) }.getOrNull() ?: continue
            p.transform(matrix)
            combined.addPath(p)
        }
        // Check if Lawnicons SVG uses stroke-only paths (common in newer Lawnicons SVGs)
        if (!strokeBased && ("stroke=" in svg && "fill=\"none\"" in svg)) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (dim * 0.065f).coerceAtLeast(2.2f)
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(combined, paint)
        BitmapDrawable(appContext.resources, bmp)
    }.getOrNull()

    private fun httpGet(urlStr: String, timeoutMs: Int): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "AperturaLauncher/2.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val ITEM_REGEX = Regex(
            """<item\s+[^>]*component="ComponentInfo\{([^/\}]+)/[^"]*\}"[^>]*drawable="([^"]+)"[^>]*/?>""",
            RegexOption.IGNORE_CASE
        )
        private val ITEM_REV_REGEX = Regex(
            """<item\s+[^>]*drawable="([^"]+)"[^>]*component="ComponentInfo\{([^/\}]+)/[^"]*\}"[^>]*/?>""",
            RegexOption.IGNORE_CASE
        )
        private val VIEWBOX_REGEX = Regex("""viewBox="([-\d.]+)\s+([-\d.]+)\s+([-\d.]+)\s+([-\d.]+)"""")
        private val PATH_D_REGEX = Regex("""<path[^>]*\sd="([^"]+)"""")

        fun parseAppFilterXml(xml: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            for (m in ITEM_REGEX.findAll(xml)) {
                val pkg = m.groupValues[1].trim()
                val drw = m.groupValues[2].trim()
                if (pkg.isNotEmpty() && drw.isNotEmpty() && pkg !in out) {
                    out[pkg] = drw
                }
            }
            for (m in ITEM_REV_REGEX.findAll(xml)) {
                val drw = m.groupValues[1].trim()
                val pkg = m.groupValues[2].trim()
                if (pkg.isNotEmpty() && drw.isNotEmpty() && pkg !in out) {
                    out[pkg] = drw
                }
            }
            return out
        }
    }
}
