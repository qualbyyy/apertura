package dev.qualbyy.drdlauncher.ui

import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import java.lang.ref.WeakReference

/**
 * Unified 0dp Metro top banner notification replacing all stock Android Toasts.
 */
object MetroNotice {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootRef: WeakReference<FrameLayout>? = null
    private var paletteProvider: (() -> ResolvedPalette)? = null
    private var appearanceProvider: (() -> AppearanceConfig)? = null
    private var safeTopProvider: (() -> Int)? = null
    private var activeBanner: View? = null
    private var dismissRunnable: Runnable? = null

    fun attach(
        rootContainer: FrameLayout,
        paletteProvider: () -> ResolvedPalette,
        appearanceProvider: () -> AppearanceConfig,
        safeTopProvider: () -> Int
    ) {
        rootRef = WeakReference(rootContainer)
        this.paletteProvider = paletteProvider
        this.appearanceProvider = appearanceProvider
        this.safeTopProvider = safeTopProvider
    }

    fun detach() {
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
        activeBanner?.let { banner ->
            (banner.parent as? ViewGroup)?.removeView(banner)
        }
        activeBanner = null
        rootRef = null
        paletteProvider = null
        appearanceProvider = null
        safeTopProvider = null
    }

    fun show(message: String, longDuration: Boolean = false) {
        val text = message.trim()
        if (text.isEmpty()) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(text, longDuration) }
            return
        }
        val root = rootRef?.get() ?: return
        val ctx = root.context
        val appearance = appearanceProvider?.invoke() ?: AppearanceConfig()
        val palette = paletteProvider?.invoke() ?: return
        val safeTop = safeTopProvider?.invoke() ?: Ds.dp(ctx, 36)

        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
        activeBanner?.let { old ->
            old.animate().cancel()
            root.removeView(old)
        }
        activeBanner = null

        val banner = TextView(ctx).apply {
            this.text = text
            Ds.applyLabel(this, appearance, palette.sheetInk, 13f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            val hPad = Ds.dp(ctx, 16)
            val vPad = Ds.dp(ctx, 12)
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(palette.sheetBg)
                setStroke(1, palette.sheetHairline)
            }
            elevation = Ds.dp(ctx, 28).toFloat()
            translationZ = Ds.dp(ctx, 28).toFloat()
            isClickable = true
            setOnClickListener { hideBanner(this, root) }
        }

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ).apply {
            topMargin = safeTop + Ds.dp(ctx, 8)
            marginStart = Ds.dp(ctx, 16)
            marginEnd = Ds.dp(ctx, 16)
        }

        banner.alpha = 0f
        banner.translationY = -Ds.dp(ctx, 18).toFloat()
        root.addView(banner, lp)
        activeBanner = banner

        banner.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(170L)
            .start()

        val hide = Runnable { hideBanner(banner, root) }
        dismissRunnable = hide
        mainHandler.postDelayed(hide, if (longDuration) 3600L else 2200L)
    }

    private fun hideBanner(banner: View, root: FrameLayout) {
        if (activeBanner !== banner) return
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
        banner.animate().cancel()
        banner.animate()
            .alpha(0f)
            .translationY(-Ds.dp(root.context, 14).toFloat())
            .setDuration(150L)
            .withEndAction {
                if (activeBanner === banner) activeBanner = null
                root.removeView(banner)
            }
            .start()
    }
}
