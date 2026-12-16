package dev.qualbyy.drdlauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/**
 * Curated preset of 32 minimalist monochrome vector icons for folders & app-grid widgets.
 * Pure Canvas stroke primitives matching Apertura's sharp 0dp Metro/Braun geometry.
 */
object FolderIconLibrary {

    enum class Preset(val id: String, val labelRu: String, val labelEn: String) {
        NONE("", "без иконки", "no icon"),
        FOLDER("folder", "папка", "folder"),
        WORK("work", "работа", "work"),
        CHAT("chat", "чат", "chat"),
        MEDIA("media", "медиа", "media"),
        MUSIC("music", "музыка", "music"),
        VIDEO("video", "видео", "video"),
        GAMES("games", "игры", "games"),
        FINANCE("finance", "финансы", "finance"),
        PHOTO("photo", "фото", "photo"),
        AI("ai", "ai", "ai"),
        BROWSER("browser", "браузер", "browser"),
        TRANSPORT("transport", "транспорт", "transport"),
        NOTES("notes", "заметки", "notes"),
        TOOLS("tools", "инструменты", "tools"),
        CODE("code", "код", "code"),
        SOCIAL("social", "соцсети", "social"),
        SHOP("shop", "покупки", "shop"),
        HEALTH("health", "здоровье", "health"),
        NEWS("news", "новости", "news"),
        BOOKS("books", "чтение", "reading"),
        CLOUD("cloud", "облако", "cloud"),
        HOME("home", "дом", "home"),
        CALENDAR("calendar", "календарь", "calendar"),
        MAIL("mail", "почта", "mail"),
        SECURITY("security", "защита", "security"),
        STAR("star", "избранное", "favorites"),
        FLASH("flash", "быстрое", "quick"),
        TERMINAL("terminal", "терминал", "terminal"),
        FILES("files", "файлы", "files"),
        STUDY("study", "учёба", "study"),
        DESIGN("design", "дизайн", "design"),
        SYSTEM("system", "система", "system");

        fun displayLabel(): String = L10n.t(labelRu, labelEn)
    }

    fun resolve(id: String?): Preset =
        Preset.entries.firstOrNull { it.id == id } ?: Preset.NONE

    fun createDrawable(context: Context, iconId: String?, tintColor: Int, sizeDp: Int = 18): Drawable? {
        val preset = resolve(iconId)
        if (preset == Preset.NONE) return null
        val sizePx = Ds.dp(context, sizeDp).coerceAtLeast(12)
        return FolderIconDrawable(preset, tintColor, sizePx).apply {
            setBounds(0, 0, sizePx, sizePx)
        }
    }

    private class FolderIconDrawable(
        private val preset: Preset,
        tintColor: Int,
        private val intrinsicSize: Int
    ) : Drawable() {

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            style = Paint.Style.STROKE
            strokeWidth = (intrinsicSize * 0.085f).coerceAtLeast(1.6f)
            strokeCap = Paint.Cap.SQUARE
            strokeJoin = Paint.Join.MITER
        }

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            style = Paint.Style.FILL
        }

        override fun getIntrinsicWidth(): Int = intrinsicSize
        override fun getIntrinsicHeight(): Int = intrinsicSize

        override fun draw(canvas: Canvas) {
            val b = bounds
            val s = minOf(b.width(), b.height()).toFloat()
            if (s <= 0f) return
            val ox = b.left + (b.width() - s) / 2f
            val oy = b.top + (b.height() - s) / 2f
            canvas.save()
            canvas.translate(ox, oy)
            val p = strokePaint
            val f = fillPaint

            when (preset) {
                Preset.NONE -> Unit
                Preset.FOLDER -> {
                    val path = Path().apply {
                        moveTo(s * 0.10f, s * 0.22f)
                        lineTo(s * 0.42f, s * 0.22f)
                        lineTo(s * 0.50f, s * 0.32f)
                        lineTo(s * 0.90f, s * 0.32f)
                        lineTo(s * 0.90f, s * 0.82f)
                        lineTo(s * 0.10f, s * 0.82f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
                Preset.WORK -> {
                    canvas.drawRect(s * 0.12f, s * 0.30f, s * 0.88f, s * 0.84f, p)
                    canvas.drawRect(s * 0.35f, s * 0.16f, s * 0.65f, s * 0.30f, p)
                    canvas.drawLine(s * 0.12f, s * 0.54f, s * 0.88f, s * 0.54f, p)
                }
                Preset.CHAT -> {
                    val path = Path().apply {
                        moveTo(s * 0.12f, s * 0.18f)
                        lineTo(s * 0.88f, s * 0.18f)
                        lineTo(s * 0.88f, s * 0.70f)
                        lineTo(s * 0.42f, s * 0.70f)
                        lineTo(s * 0.22f, s * 0.86f)
                        lineTo(s * 0.22f, s * 0.70f)
                        lineTo(s * 0.12f, s * 0.70f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
                Preset.MEDIA -> {
                    val path = Path().apply {
                        moveTo(s * 0.24f, s * 0.16f)
                        lineTo(s * 0.84f, s * 0.50f)
                        lineTo(s * 0.24f, s * 0.84f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
                Preset.MUSIC -> {
                    canvas.drawLine(s * 0.22f, s * 0.78f, s * 0.22f, s * 0.44f, p)
                    canvas.drawLine(s * 0.41f, s * 0.78f, s * 0.41f, s * 0.20f, p)
                    canvas.drawLine(s * 0.60f, s * 0.78f, s * 0.60f, s * 0.34f, p)
                    canvas.drawLine(s * 0.79f, s * 0.78f, s * 0.79f, s * 0.52f, p)
                }
                Preset.VIDEO -> {
                    canvas.drawRect(s * 0.12f, s * 0.22f, s * 0.88f, s * 0.78f, p)
                    canvas.drawLine(s * 0.28f, s * 0.22f, s * 0.28f, s * 0.78f, p)
                    canvas.drawLine(s * 0.72f, s * 0.22f, s * 0.72f, s * 0.78f, p)
                    canvas.drawLine(s * 0.12f, s * 0.50f, s * 0.28f, s * 0.50f, p)
                    canvas.drawLine(s * 0.72f, s * 0.50f, s * 0.88f, s * 0.50f, p)
                }
                Preset.GAMES -> {
                    canvas.drawRect(s * 0.10f, s * 0.28f, s * 0.90f, s * 0.74f, p)
                    canvas.drawLine(s * 0.24f, s * 0.51f, s * 0.42f, s * 0.51f, p)
                    canvas.drawLine(s * 0.33f, s * 0.42f, s * 0.33f, s * 0.60f, p)
                    canvas.drawCircle(s * 0.66f, s * 0.46f, s * 0.045f, f)
                    canvas.drawCircle(s * 0.76f, s * 0.56f, s * 0.045f, f)
                }
                Preset.FINANCE -> {
                    canvas.drawRect(s * 0.10f, s * 0.24f, s * 0.90f, s * 0.78f, p)
                    canvas.drawLine(s * 0.10f, s * 0.42f, s * 0.90f, s * 0.42f, p)
                    canvas.drawLine(s * 0.22f, s * 0.62f, s * 0.44f, s * 0.62f, p)
                }
                Preset.PHOTO -> {
                    canvas.drawRect(s * 0.10f, s * 0.26f, s * 0.90f, s * 0.80f, p)
                    canvas.drawRect(s * 0.34f, s * 0.16f, s * 0.66f, s * 0.26f, p)
                    canvas.drawCircle(s * 0.50f, s * 0.53f, s * 0.16f, p)
                }
                Preset.AI -> {
                    // 4-blade architectural aperture mark
                    canvas.drawRect(s * 0.14f, s * 0.14f, s * 0.86f, s * 0.86f, p)
                    canvas.drawLine(s * 0.50f, s * 0.14f, s * 0.50f, s * 0.38f, p)
                    canvas.drawLine(s * 0.50f, s * 0.62f, s * 0.50f, s * 0.86f, p)
                    canvas.drawLine(s * 0.14f, s * 0.50f, s * 0.38f, s * 0.50f, p)
                    canvas.drawLine(s * 0.62f, s * 0.50f, s * 0.86f, s * 0.50f, p)
                }
                Preset.BROWSER -> {
                    canvas.drawCircle(s * 0.50f, s * 0.50f, s * 0.37f, p)
                    canvas.drawLine(s * 0.13f, s * 0.50f, s * 0.87f, s * 0.50f, p)
                    canvas.drawOval(s * 0.33f, s * 0.13f, s * 0.67f, s * 0.87f, p)
                }
                Preset.TRANSPORT -> {
                    canvas.drawCircle(s * 0.50f, s * 0.50f, s * 0.37f, p)
                    val path = Path().apply {
                        moveTo(s * 0.66f, s * 0.34f)
                        lineTo(s * 0.55f, s * 0.55f)
                        lineTo(s * 0.34f, s * 0.66f)
                        lineTo(s * 0.45f, s * 0.45f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
                Preset.NOTES -> {
                    canvas.drawRect(s * 0.18f, s * 0.12f, s * 0.82f, s * 0.88f, p)
                    canvas.drawLine(s * 0.32f, s * 0.34f, s * 0.68f, s * 0.34f, p)
                    canvas.drawLine(s * 0.32f, s * 0.52f, s * 0.68f, s * 0.52f, p)
                    canvas.drawLine(s * 0.32f, s * 0.70f, s * 0.56f, s * 0.70f, p)
                }
                Preset.TOOLS -> {
                    canvas.drawLine(s * 0.16f, s * 0.28f, s * 0.84f, s * 0.28f, p)
                    canvas.drawLine(s * 0.16f, s * 0.50f, s * 0.84f, s * 0.50f, p)
                    canvas.drawLine(s * 0.16f, s * 0.72f, s * 0.84f, s * 0.72f, p)
                    canvas.drawRect(s * 0.28f, s * 0.21f, s * 0.40f, s * 0.35f, f)
                    canvas.drawRect(s * 0.60f, s * 0.43f, s * 0.72f, s * 0.57f, f)
                    canvas.drawRect(s * 0.38f, s * 0.65f, s * 0.50f, s * 0.79f, f)
                }
                Preset.CODE -> {
                    val left = Path().apply {
                        moveTo(s * 0.34f, s * 0.26f)
                        lineTo(s * 0.14f, s * 0.50f)
                        lineTo(s * 0.34f, s * 0.74f)
                    }
                    val right = Path().apply {
                        moveTo(s * 0.66f, s * 0.26f)
                        lineTo(s * 0.86f, s * 0.50f)
                        lineTo(s * 0.66f, s * 0.74f)
                    }
                    canvas.drawPath(left, p)
                    canvas.drawPath(right, p)
                    canvas.drawLine(s * 0.56f, s * 0.22f, s * 0.44f, s * 0.78f, p)
                }
                Preset.SOCIAL -> {
                    canvas.drawCircle(s * 0.36f, s * 0.34f, s * 0.13f, p)
                    canvas.drawArc(s * 0.12f, s * 0.54f, s * 0.60f, s * 0.94f, 180f, 180f, false, p)
                    canvas.drawCircle(s * 0.68f, s * 0.38f, s * 0.10f, p)
                    canvas.drawArc(s * 0.50f, s * 0.58f, s * 0.88f, s * 0.92f, 180f, 180f, false, p)
                }
                Preset.SHOP -> {
                    canvas.drawRect(s * 0.16f, s * 0.34f, s * 0.84f, s * 0.86f, p)
                    canvas.drawArc(s * 0.34f, s * 0.14f, s * 0.66f, s * 0.46f, 180f, 180f, false, p)
                }
                Preset.HEALTH -> {
                    val path = Path().apply {
                        moveTo(s * 0.10f, s * 0.52f)
                        lineTo(s * 0.30f, s * 0.52f)
                        lineTo(s * 0.40f, s * 0.24f)
                        lineTo(s * 0.54f, s * 0.78f)
                        lineTo(s * 0.66f, s * 0.44f)
                        lineTo(s * 0.74f, s * 0.52f)
                        lineTo(s * 0.90f, s * 0.52f)
                    }
                    canvas.drawPath(path, p)
                }
                Preset.NEWS -> {
                    canvas.drawRect(s * 0.12f, s * 0.16f, s * 0.88f, s * 0.84f, p)
                    canvas.drawRect(s * 0.24f, s * 0.28f, s * 0.52f, s * 0.54f, p)
                    canvas.drawLine(s * 0.62f, s * 0.32f, s * 0.78f, s * 0.32f, p)
                    canvas.drawLine(s * 0.62f, s * 0.48f, s * 0.78f, s * 0.48f, p)
                    canvas.drawLine(s * 0.24f, s * 0.68f, s * 0.78f, s * 0.68f, p)
                }
                Preset.BOOKS -> {
                    canvas.drawRect(s * 0.12f, s * 0.20f, s * 0.50f, s * 0.82f, p)
                    canvas.drawRect(s * 0.50f, s * 0.20f, s * 0.88f, s * 0.82f, p)
                }
                Preset.CLOUD -> {
                    val path = Path().apply {
                        moveTo(s * 0.24f, s * 0.74f)
                        lineTo(s * 0.78f, s * 0.74f)
                        lineTo(s * 0.88f, s * 0.62f)
                        lineTo(s * 0.88f, s * 0.50f)
                        lineTo(s * 0.74f, s * 0.42f)
                        lineTo(s * 0.66f, s * 0.26f)
                        lineTo(s * 0.38f, s * 0.26f)
                        lineTo(s * 0.30f, s * 0.42f)
                        lineTo(s * 0.14f, s * 0.48f)
                        lineTo(s * 0.14f, s * 0.64f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
                Preset.HOME -> {
                    val path = Path().apply {
                        moveTo(s * 0.14f, s * 0.48f)
                        lineTo(s * 0.50f, s * 0.16f)
                        lineTo(s * 0.86f, s * 0.48f)
                    }
                    canvas.drawPath(path, p)
                    canvas.drawRect(s * 0.22f, s * 0.46f, s * 0.78f, s * 0.84f, p)
                }
                Preset.CALENDAR -> {
                    canvas.drawRect(s * 0.14f, s * 0.22f, s * 0.86f, s * 0.84f, p)
                    canvas.drawLine(s * 0.14f, s * 0.42f, s * 0.86f, s * 0.42f, p)
                    canvas.drawLine(s * 0.34f, s * 0.14f, s * 0.34f, s * 0.28f, p)
                    canvas.drawLine(s * 0.66f, s * 0.14f, s * 0.66f, s * 0.28f, p)
                }
                Preset.MAIL -> {
                    canvas.drawRect(s * 0.10f, s * 0.22f, s * 0.90f, s * 0.78f, p)
                    val flap = Path().apply {
                        moveTo(s * 0.10f, s * 0.22f)
                        lineTo(s * 0.50f, s * 0.56f)
                        lineTo(s * 0.90f, s * 0.22f)
                    }
                    canvas.drawPath(flap, p)
                }
                Preset.SECURITY -> {
                    canvas.drawRect(s * 0.20f, s * 0.44f, s * 0.80f, s * 0.86f, p)
                    canvas.drawArc(s * 0.32f, s * 0.16f, s * 0.68f, s * 0.54f, 180f, 180f, false, p)
                    canvas.drawLine(s * 0.50f, s * 0.60f, s * 0.50f, s * 0.72f, p)
                }
                Preset.STAR -> {
                    val path = Path().apply {
                        moveTo(s * 0.50f, s * 0.12f)
                        lineTo(s * 0.61f, s * 0.38f)
                        lineTo(s * 0.88f, s * 0.38f)
                        lineTo(s * 0.66f, s * 0.56f)
                        lineTo(s * 0.74f, s * 0.84f)
                        lineTo(s * 0.50f, s * 0.68f)
                        lineTo(s * 0.26f, s * 0.84f)
                        lineTo(s * 0.34f, s * 0.56f)
                        lineTo(s * 0.12f, s * 0.38f)
                        lineTo(s * 0.39f, s * 0.38f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
                Preset.FLASH -> {
                    val path = Path().apply {
                        moveTo(s * 0.56f, s * 0.12f)
                        lineTo(s * 0.24f, s * 0.54f)
                        lineTo(s * 0.50f, s * 0.54f)
                        lineTo(s * 0.44f, s * 0.88f)
                        lineTo(s * 0.76f, s * 0.46f)
                        lineTo(s * 0.50f, s * 0.46f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
                Preset.TERMINAL -> {
                    canvas.drawRect(s * 0.10f, s * 0.18f, s * 0.90f, s * 0.82f, p)
                    val gt = Path().apply {
                        moveTo(s * 0.26f, s * 0.36f)
                        lineTo(s * 0.44f, s * 0.50f)
                        lineTo(s * 0.26f, s * 0.64f)
                    }
                    canvas.drawPath(gt, p)
                    canvas.drawLine(s * 0.52f, s * 0.64f, s * 0.74f, s * 0.64f, p)
                }
                Preset.FILES -> {
                    canvas.drawLine(s * 0.50f, s * 0.16f, s * 0.50f, s * 0.66f, p)
                    val arr = Path().apply {
                        moveTo(s * 0.32f, s * 0.48f)
                        lineTo(s * 0.50f, s * 0.66f)
                        lineTo(s * 0.68f, s * 0.48f)
                    }
                    canvas.drawPath(arr, p)
                    canvas.drawLine(s * 0.18f, s * 0.82f, s * 0.82f, s * 0.82f, p)
                }
                Preset.STUDY -> {
                    val cap = Path().apply {
                        moveTo(s * 0.10f, s * 0.40f)
                        lineTo(s * 0.50f, s * 0.20f)
                        lineTo(s * 0.90f, s * 0.40f)
                        lineTo(s * 0.50f, s * 0.60f)
                        close()
                    }
                    canvas.drawPath(cap, p)
                    val base = Path().apply {
                        moveTo(s * 0.26f, s * 0.50f)
                        lineTo(s * 0.26f, s * 0.74f)
                        lineTo(s * 0.50f, s * 0.82f)
                        lineTo(s * 0.74f, s * 0.74f)
                        lineTo(s * 0.74f, s * 0.50f)
                    }
                    canvas.drawPath(base, p)
                }
                Preset.DESIGN -> {
                    canvas.drawRect(s * 0.16f, s * 0.16f, s * 0.64f, s * 0.64f, p)
                    canvas.drawCircle(s * 0.64f, s * 0.64f, s * 0.22f, p)
                }
                Preset.SYSTEM -> {
                    canvas.drawRect(s * 0.28f, s * 0.28f, s * 0.72f, s * 0.72f, p)
                    canvas.drawLine(s * 0.40f, s * 0.12f, s * 0.40f, s * 0.28f, p)
                    canvas.drawLine(s * 0.60f, s * 0.12f, s * 0.60f, s * 0.28f, p)
                    canvas.drawLine(s * 0.40f, s * 0.72f, s * 0.40f, s * 0.88f, p)
                    canvas.drawLine(s * 0.60f, s * 0.72f, s * 0.60f, s * 0.88f, p)
                    canvas.drawLine(s * 0.12f, s * 0.40f, s * 0.28f, s * 0.40f, p)
                    canvas.drawLine(s * 0.12f, s * 0.60f, s * 0.28f, s * 0.60f, p)
                    canvas.drawLine(s * 0.72f, s * 0.40f, s * 0.88f, s * 0.40f, p)
                    canvas.drawLine(s * 0.72f, s * 0.60f, s * 0.88f, s * 0.60f, p)
                }
            }
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            strokePaint.alpha = alpha
            fillPaint.alpha = alpha
        }

        override fun setColorFilter(cf: ColorFilter?) {
            strokePaint.colorFilter = cf
            fillPaint.colorFilter = cf
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
