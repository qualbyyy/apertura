package dev.qualbyy.drdlauncher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.text.method.PasswordTransformationMethod
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.TextViewCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import dev.qualbyy.drdlauncher.data.AccentPreset
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import kotlin.math.max

/**
 * Unified Typographic Metro presenter (0dp sharp geometry, Pivot navigation,
 * 2-line setting items, rectangular switches, and IME/cutout-safe insets).
 */
class SheetSurface(
    private val context: Context,
    private val container: FrameLayout,
    private val onBlurChange: ((Boolean) -> Unit)? = null
) {
    private data class SheetEntry(
        val view: View,
        val bgTarget: View = view,
        var onCancel: (() -> Unit)? = null,
        var onBackInterceptor: (() -> Boolean)? = null,
        var onReveal: (() -> Unit)? = null
    )

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()
    private var dismissing = false
    private val backStack = ArrayDeque<SheetEntry>()
    private var activePivotScrolls: MutableMap<Int, ScrollView> = mutableMapOf()
    private var activePivotTab: Int = 0

    fun currentPivotScrollY(): Int = activePivotScrolls[activePivotTab]?.scrollY ?: 0
    val stackDepth: Int get() = backStack.size

    val isOpen: Boolean
        get() = !dismissing && container.visibility == View.VISIBLE && container.childCount > 0

    /** Live-updates the translucent background color of all currently presented sheets. */
    fun updateSheetBackground(color: Int) {
        backStack.forEach { entry ->
            entry.bgTarget.setBackgroundColor(color)
        }
    }

    fun setTopBackInterceptor(interceptor: (() -> Boolean)?) {
        backStack.lastOrNull()?.onBackInterceptor = interceptor
    }

    fun setTopOnReveal(callback: (() -> Unit)?) {
        backStack.lastOrNull()?.onReveal = callback
    }

    /** Handles Back logically: inner overlay -> pop top sheet -> dismiss root sheet. */
    fun handleBack(): Boolean {
        if (!isOpen) return false
        val top = backStack.lastOrNull()
        if (top?.onBackInterceptor?.invoke() == true) {
            return true
        }
        if (backStack.size > 1) {
            pop(triggerCancel = true)
            return true
        }
        dismiss()
        return true
    }

    /** Pops the top pushed sheet without triggering onCancel, or dismisses if at root. */
    fun popOrDismiss() {
        if (backStack.size > 1) {
            pop(triggerCancel = false)
        } else {
            dismiss(triggerCancel = false)
        }
    }

    private fun clearStackAndNotifyCancel() {
        while (backStack.isNotEmpty()) {
            val entry = backStack.removeLast()
            val cb = entry.onCancel
            entry.onCancel = null
            cb?.invoke()
        }
        activePivotScrolls.clear()
    }

    private fun pop(triggerCancel: Boolean) {
        if (backStack.size <= 1) {
            dismiss()
            return
        }
        context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(container.windowToken, 0)
        val removed = backStack.removeLast()
        if (triggerCancel) {
            val cb = removed.onCancel
            removed.onCancel = null
            cb?.invoke()
        }
        container.removeView(removed.view)
        val revealed = backStack.lastOrNull()
        if (revealed != null) {
            revealed.view.visibility = View.VISIBLE
            val onRev = revealed.onReveal
            if (onRev != null) {
                container.post {
                    if (backStack.lastOrNull() === revealed) {
                        onRev.invoke()
                    }
                }
            }
        }
    }

    fun dismiss(triggerCancel: Boolean = true) {
        if (container.visibility != View.VISIBLE || dismissing) return
        dismissing = true
        if (triggerCancel) {
            clearStackAndNotifyCancel()
        } else {
            backStack.clear()
            activePivotScrolls.clear()
        }
        context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(container.windowToken, 0)
        onBlurChange?.invoke(false)

        container.animate().setListener(null).withEndAction(null).cancel()
        container.animate()
            .alpha(0f)
            .setDuration(140)
            .withEndAction {
                container.removeAllViews()
                container.visibility = View.GONE
                container.alpha = 1f
                dismissing = false
            }
            .start()
    }

    /** Full-canvas Metro screen (used by Pivot Settings Hub & Widget Studio). */
    fun presentFull(
        kicker: String,
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        headerView: View?,
        bodyView: View,
        footerActions: List<Pair<String, () -> Unit>> = emptyList(),
        animate: Boolean = true,
        push: Boolean = false,
        onCancel: (() -> Unit)? = null
    ) {
        container.animate().setListener(null).withEndAction(null).cancel()
        dismissing = false
        val isPushed = push && backStack.isNotEmpty()
        if (isPushed) {
            backStack.lastOrNull()?.view?.visibility = View.GONE
        } else {
            clearStackAndNotifyCancel()
            container.removeAllViews()
        }
        onBlurChange?.invoke(true)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.sheetBg)
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val entry = SheetEntry(view = root, onCancel = onCancel)

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val cutout = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.displayCutout())
            val nav = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(
                0,
                max(dp(24), cutout.top + dp(8)),
                0,
                max(max(dp(18), nav.bottom), ime.bottom)
            )
            if (ime.bottom > 0) {
                v.post {
                    v.findFocus()?.let { focused ->
                        focused.requestRectangleOnScreen(
                            android.graphics.Rect(0, 0, focused.width, focused.height + dp(28)),
                            false
                        )
                    }
                }
            }
            insets
        }

        // Top kicker + back/close row
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(Ds.SPACE_LG), dp(4), dp(Ds.SPACE_LG), 0)
        }
        topBar.addView(TextView(context).apply {
            text = kicker
            Ds.applyKicker(this, appearance, palette.sheetInkMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(context).apply {
            text = if (isPushed) L10n.back else L10n.close
            Ds.applyLabel(this, appearance, palette.sheetInkSecondary)
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
            setOnClickListener {
                Haptics.tick(this)
                handleBack()
            }
        })
        root.addView(topBar)

        if (headerView != null) {
            root.addView(headerView)
        }

        root.addView(bodyView.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        })

        if (footerActions.isNotEmpty()) {
            root.addView(hairline(palette))
            val compactRow = footerActions.size >= 3
            val footer = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (compactRow) Gravity.CENTER_VERTICAL else Gravity.END or Gravity.CENTER_VERTICAL
                setPadding(dp(Ds.SPACE_LG), dp(10), dp(Ds.SPACE_LG), dp(6))
            }
            footerActions.forEachIndexed { idx, (label, action) ->
                val isDanger = label.equals(L10n.delete, ignoreCase = true) || label.equals("удалить", ignoreCase = true)
                val isPrimary = !isDanger && idx == footerActions.lastIndex
                footer.addView(
                    metroButton(label, palette, appearance, primary = isPrimary, isDanger = isDanger, compact = compactRow) {
                        action()
                    }.apply {
                        layoutParams = if (compactRow) {
                            LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f).apply {
                                if (idx > 0) marginStart = dp(8)
                            }
                        } else {
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                dp(Ds.TOUCH_MIN_DP)
                            ).apply { if (idx > 0) marginStart = dp(10) }
                        }
                    }
                )
            }
            root.addView(footer)
        }

        backStack.addLast(entry)
        container.addView(root)
        container.visibility = View.VISIBLE
        if (animate) {
            if (!isPushed) {
                container.alpha = 0f
                container.animate().alpha(1f).setDuration(180).start()
            }
            root.translationX = dp(36).toFloat()
            SpringAnimation(root, DynamicAnimation.TRANSLATION_X, 0f).apply {
                spring = SpringForce(0f)
                    .setStiffness(SpringForce.STIFFNESS_MEDIUM)
                    .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
                start()
            }
        } else {
            container.alpha = 1f
            root.translationX = 0f
        }
        ViewCompat.requestApplyInsets(root)
    }

    /** Swipeable Metro Pivot hub with giant lowercase category headers. */
    fun presentPivotHub(
        kicker: String,
        categories: List<Pair<String, View>>,
        initialTab: Int,
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        animate: Boolean = true,
        initialScrollY: Int = 0,
        onTabChanged: ((Int) -> Unit)? = null
    ) {
        val safeInitial = initialTab.coerceIn(0, (categories.size - 1).coerceAtLeast(0))
        activePivotScrolls.clear()
        activePivotTab = safeInitial
        var scrollRestored = false

        val headerScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(dp(Ds.SPACE_LG), 0, dp(Ds.SPACE_LG), dp(10))
        }
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headerTvs = mutableListOf<TextView>()

        val pager = ViewPager2(context).apply {
            offscreenPageLimit = 1
            adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount(): Int = categories.size
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                    val scroll = PivotPageScrollView(parent.context).apply {
                        isVerticalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                        isNestedScrollingEnabled = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                    return object : RecyclerView.ViewHolder(scroll) {}
                }

                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val scroll = holder.itemView as ScrollView
                    activePivotScrolls[position] = scroll
                    scroll.removeAllViews()
                    val pageContent = categories[position].second
                    (pageContent.parent as? ViewGroup)?.removeView(pageContent)
                    val wrap = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(Ds.SPACE_LG), dp(8), dp(Ds.SPACE_LG), dp(24))
                        addView(pageContent)
                    }
                    scroll.addView(wrap)
                    if (!scrollRestored && position == safeInitial && initialScrollY > 0) {
                        scrollRestored = true
                        scroll.post { scroll.scrollTo(0, initialScrollY) }
                    }
                }
            }
        }

        fun updateHeaders(activeIdx: Int, smooth: Boolean = true) {
            headerTvs.forEachIndexed { idx, tv ->
                val isActive = idx == activeIdx
                Ds.applyPivotHeader(tv, appearance, palette.sheetInk, isActive)
                if (isActive) {
                    headerScroll.post {
                        val targetX = tv.left.coerceAtLeast(0)
                        if (smooth) headerScroll.smoothScrollTo(targetX, 0)
                        else headerScroll.scrollTo(targetX, 0)
                    }
                }
            }
        }

        categories.forEachIndexed { idx, (label, _) ->
            val tv = TextView(context).apply {
                text = label
                setPadding(0, dp(2), dp(24), dp(4))
                minimumHeight = dp(Ds.TOUCH_MIN_DP)
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener {
                    Haptics.tick(this)
                    pager.setCurrentItem(idx, true)
                }
            }
            headerTvs.add(tv)
            headerRow.addView(tv)
        }
        // Trailing spacer so even the last Pivot category snaps cleanly to the left edge
        headerRow.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                context.resources.displayMetrics.widthPixels,
                1
            )
        })
        headerScroll.addView(headerRow)

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                activePivotTab = position
                updateHeaders(position, smooth = true)
                onTabChanged?.invoke(position)
            }
        })

        updateHeaders(safeInitial, smooth = false)
        if (safeInitial > 0) {
            pager.setCurrentItem(safeInitial, false)
        }

        presentFull(
            kicker = kicker,
            palette = palette,
            appearance = appearance,
            headerView = headerScroll,
            bodyView = pager,
            animate = animate
        )
    }

    /** Compact sharp Metro bottom panel (0dp corners, 1px top hairline) for quick actions & JS prompt. */
    fun presentPanel(
        kicker: String,
        title: String,
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        content: View,
        footerActions: List<Pair<String, () -> Unit>> = emptyList(),
        push: Boolean = false,
        onCancel: (() -> Unit)? = null
    ) {
        container.animate().setListener(null).withEndAction(null).cancel()
        dismissing = false
        val isPushed = push && backStack.isNotEmpty()
        if (isPushed) {
            backStack.lastOrNull()?.view?.visibility = View.GONE
        } else {
            clearStackAndNotifyCancel()
            container.removeAllViews()
        }
        onBlurChange?.invoke(true)

        val wrapper = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val scrim = View(context).apply {
            setBackgroundColor(0x66000000)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { handleBack() }
        }
        wrapper.addView(scrim)

        val maxH = (context.resources.displayMetrics.heightPixels * 0.72f).toInt()
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            setBackgroundColor(palette.sheetBg)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        val entry = SheetEntry(view = wrapper, bgTarget = panel, onCancel = onCancel)

        val scroll = MaxHeightScrollView(context, maxH).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }

        ViewCompat.setOnApplyWindowInsetsListener(panel) { v, insets ->
            val cutout = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.displayCutout())
            val nav = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomPad = max(max(dp(18), nav.bottom), ime.bottom)
            v.setPadding(0, 0, 0, bottomPad)
            val screenH = context.resources.displayMetrics.heightPixels
            val chromeReserve = max(dp(24), cutout.top + dp(12)) + dp(164) + bottomPad
            val nextMaxH = if (ime.bottom > 0) {
                (screenH - chromeReserve).coerceIn(dp(110), maxH)
            } else {
                maxH
            }
            if (scroll.maxH != nextMaxH) {
                scroll.maxH = nextMaxH
                scroll.requestLayout()
            }
            if (ime.bottom > 0) {
                scroll.post {
                    v.findFocus()?.let { focused ->
                        focused.requestRectangleOnScreen(
                            android.graphics.Rect(0, 0, focused.width, focused.height + dp(28)),
                            false
                        )
                    }
                }
            }
            insets
        }

        panel.addView(hairline(palette))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(Ds.SPACE_LG), dp(14), dp(Ds.SPACE_LG), dp(10))
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(context).apply {
            text = kicker
            Ds.applyKicker(this, appearance, palette.sheetInkMuted)
        })
        titleCol.addView(TextView(context).apply {
            text = title
            Ds.applyTitle(this, appearance, palette.sheetInk, 24f)
            setPadding(0, dp(2), 0, 0)
        })
        header.addView(titleCol)
        header.addView(TextView(context).apply {
            text = if (isPushed) L10n.back else L10n.close
            Ds.applyLabel(this, appearance, palette.sheetInkSecondary)
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
            setOnClickListener {
                Haptics.tick(this)
                handleBack()
            }
        })
        panel.addView(header)

        val bodyWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(Ds.SPACE_LG), dp(4), dp(Ds.SPACE_LG), dp(10))
            addView(content)
        }
        scroll.addView(bodyWrap)
        panel.addView(scroll)

        if (footerActions.isNotEmpty()) {
            panel.addView(hairline(palette))
            val compactRow = footerActions.size >= 3
            val footer = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (compactRow) Gravity.CENTER_VERTICAL else Gravity.END or Gravity.CENTER_VERTICAL
                setPadding(dp(Ds.SPACE_LG), dp(10), dp(Ds.SPACE_LG), 0)
            }
            footerActions.forEachIndexed { idx, (label, action) ->
                val isDanger = label.equals(L10n.delete, ignoreCase = true) || label.equals("удалить", ignoreCase = true)
                val isPrimary = !isDanger && idx == footerActions.lastIndex
                footer.addView(
                    metroButton(label, palette, appearance, primary = isPrimary, isDanger = isDanger, compact = compactRow) {
                        action()
                    }.apply {
                        layoutParams = if (compactRow) {
                            LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f).apply {
                                if (idx > 0) marginStart = dp(8)
                            }
                        } else {
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                dp(Ds.TOUCH_MIN_DP)
                            ).apply { if (idx > 0) marginStart = dp(10) }
                        }
                    }
                )
            }
            panel.addView(footer)
        }

        wrapper.addView(panel)
        backStack.addLast(entry)
        container.addView(wrapper)
        if (!isPushed) {
            container.alpha = 0f
            container.animate().alpha(1f).setDuration(160).start()
        }
        panel.translationY = dp(40).toFloat()
        container.visibility = View.VISIBLE
        SpringAnimation(panel, DynamicAnimation.TRANSLATION_Y, 0f).apply {
            spring = SpringForce(0f)
                .setStiffness(SpringForce.STIFFNESS_LOW)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
            start()
        }
        ViewCompat.requestApplyInsets(panel)
    }

    fun hairline(palette: ResolvedPalette): View = View(context).apply {
        setBackgroundColor(palette.sheetHairline)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
    }

    fun metroHeader(title: String, palette: ResolvedPalette, appearance: AppearanceConfig): TextView =
        TextView(context).apply {
            text = title
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
            setPadding(dp(Ds.SPACE_LG), 0, dp(Ds.SPACE_LG), dp(10))
        }

    fun metroSectionLabel(text: String, palette: ResolvedPalette, appearance: AppearanceConfig): TextView =
        TextView(context).apply {
            this.text = text
            Ds.applyKicker(this, appearance, palette.sheetInkMuted)
            setPadding(0, dp(24), 0, dp(8))
        }

    /** Classic two-line Windows Phone / Metrov setting item. */
    fun metroRow(
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        title: String,
        subtitle: String? = null,
        isDanger: Boolean = false,
        onClick: (TextView?) -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(0, dp(10), 0, dp(10))
            attachTextPress()
        }
        row.addView(TextView(context).apply {
            text = title
            Ds.applySettingTitle(this, appearance, if (isDanger) palette.danger else palette.sheetInk)
        })
        val subTv = subtitle?.let {
            TextView(context).apply {
                text = it
                Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
                setPadding(0, dp(2), 0, 0)
            }
        }
        if (subTv != null) row.addView(subTv)
        row.setOnClickListener {
            Haptics.tick(it)
            onClick(subTv)
        }
        return row
    }

    /** Sharp rectangular Metro toggle switch with live "вкл / выкл" subtitle. */
    fun metroToggleRow(
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        title: String,
        initial: Boolean,
        onControllerReady: (((Boolean) -> Unit) -> Unit)? = null,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        var state = initial
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(58)
            setPadding(0, dp(10), 0, dp(10))
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = dp(16) }
        }
        textCol.addView(TextView(context).apply {
            text = title
            Ds.applySettingTitle(this, appearance, palette.sheetInk)
        })
        val subTv = TextView(context).apply {
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(2), 0, 0)
        }
        textCol.addView(subTv)
        row.addView(textCol)

        val switchBox = FrameLayout(context).apply {
            setPadding(dp(3), dp(3), dp(3), dp(3))
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(24))
        }
        val thumb = View(context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(14), dp(18), Gravity.CENTER_VERTICAL)
        }
        switchBox.addView(thumb)

        fun renderSwitch(animate: Boolean) {
            subTv.text = if (state) L10n.on else L10n.off
            switchBox.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(if (state) palette.accent else Color.TRANSPARENT)
                setStroke(dp(1) + 1, if (state) palette.accent else palette.sheetInkSecondary)
            }
            thumb.setBackgroundColor(if (state) Ds.contrastInkFor(palette.accent) else palette.sheetInk)
            val targetX = if (state) dp(28).toFloat() else 0f
            if (animate) {
                thumb.animate().translationX(targetX).setDuration(130).start()
            } else {
                thumb.translationX = targetX
            }
        }
        renderSwitch(false)
        onControllerReady?.invoke { nextState ->
            state = nextState
            renderSwitch(true)
        }

        row.setOnClickListener {
            state = !state
            Haptics.tick(it)
            renderSwitch(true)
            onToggle(state)
        }
        row.addView(switchBox)
        return row
    }

    /** Horizontal Metro typographic selector with sharp 2dp accent underline. */
    fun metroOptionStrip(
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        options: List<String>,
        initialIndex: Int,
        onControllerReady: (((Int) -> Unit) -> Unit)? = null,
        onSelect: (Int) -> Unit
    ): View {
        var active = initialIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
        val scroll = SmartHorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(24))
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val items = mutableListOf<Pair<TextView, View>>()

        fun refresh() {
            items.forEachIndexed { idx, (tv, bar) ->
                val selected = idx == active
                tv.setTextColor(if (selected) palette.sheetInk else palette.sheetInkMuted)
                bar.setBackgroundColor(if (selected) palette.accent else Color.TRANSPARENT)
            }
        }

        options.forEachIndexed { idx, label ->
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                minimumHeight = dp(Ds.TOUCH_MIN_DP)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), dp(20), dp(4))
            }
            val tv = TextView(context).apply {
                text = label
                Ds.applySettingTitle(this, appearance, palette.sheetInk)
                textSize = 16f
                setPadding(0, 0, 0, dp(6))
            }
            val bar = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2))
            }
            col.addView(tv)
            col.addView(bar)
            col.setOnClickListener {
                active = idx
                Haptics.tick(it)
                refresh()
                onSelect(idx)
            }
            items.add(tv to bar)
            row.addView(col)
        }
        refresh()
        onControllerReady?.invoke { idx ->
            if (idx in options.indices) {
                active = idx
                refresh()
            }
        }
        scroll.addView(row)
        return scroll
    }

    /** Sharp square Metro accent color swatch picker. */
    fun metroAccentPicker(
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        selected: AccentPreset,
        onSelect: (AccentPreset) -> Unit
    ): View {
        val wrapper = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val scroll = SmartHorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(24))
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(6))
        }
        val labelView = TextView(context).apply {
            text = selected.label
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(4), 0, 0)
        }

        var currentSelected = selected
        val boxes = mutableListOf<Pair<AccentPreset, FrameLayout>>()
        fun refreshSwatches() {
            boxes.forEach { (preset, box) ->
                val isSel = preset == currentSelected
                box.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(Color.TRANSPARENT)
                    if (isSel) setStroke(dp(2), palette.sheetInk)
                }
            }
        }

        AccentPreset.entries.forEach { preset ->
            val swatchColor = when (preset) {
                AccentPreset.MONO -> palette.sheetInk
                AccentPreset.WALLPAPER -> palette.wallpaperAccent ?: palette.sheetInk
                else -> preset.colorInt ?: palette.sheetInk
            }
            val box = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
                    .apply { marginEnd = dp(10) }
                setPadding(dp(5), dp(5), dp(5), dp(5))
            }
            box.addView(View(context).apply {
                setBackgroundColor(swatchColor)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            })
            box.setOnClickListener {
                Haptics.tick(it)
                currentSelected = preset
                labelView.text = preset.label
                refreshSwatches()
                onSelect(preset)
            }
            boxes.add(preset to box)
            row.addView(box)
        }
        refreshSwatches()
        scroll.addView(row)
        wrapper.addView(scroll)
        wrapper.addView(labelView)
        return wrapper
    }

    /** Sharp 0dp Metro continuous slider with 2dp track, accent fill, vertical thumb, and 10% haptic ticks. */
    @SuppressLint("ClickableViewAccessibility")
    fun metroSlider(
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        min: Float,
        max: Float,
        initial: Float,
        tickStep: Float = 0.10f,
        valueFormatter: (Float) -> String = { "${kotlin.math.round(it * 100f).toInt()}%" },
        resetValue: Float? = null,
        onChangeFinished: ((Float) -> Unit)? = null,
        onChanged: (Float) -> Unit
    ): View {
        val safeMax = if (max > min) max else min + 1f
        var current = initial.coerceIn(min, safeMax)
        var lastTickBucket = kotlin.math.floor((current / tickStep).toDouble()).toInt()

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
        }

        val valueTv = TextView(context).apply {
            text = valueFormatter(current)
            Ds.applyMicro(this, appearance, palette.sheetInk)
            textSize = 12f
            fontFeatureSettings = "tnum"
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            minWidth = dp(48)
            setPadding(dp(12), 0, 0, 0)
        }

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.sheetHairline
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
            style = Paint.Style.FILL
        }
        val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.sheetInk
            style = Paint.Style.FILL
        }

        val sliderView = object : View(context) {
            private val trackH = dp(2).toFloat().coerceAtLeast(2f)
            private val thumbW = dp(3).toFloat().coerceAtLeast(3f)
            private val thumbH = dp(20).toFloat()
            private val padH = dp(6).toFloat()

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val left = padH
                val right = (width - padH).coerceAtLeast(left + 1f)
                val usableW = right - left
                val cy = height / 2f
                val frac = ((current - min) / (safeMax - min)).coerceIn(0f, 1f)
                val thumbX = left + usableW * frac

                canvas.drawRect(left, cy - trackH / 2f, right, cy + trackH / 2f, trackPaint)
                canvas.drawRect(left, cy - trackH / 2f, thumbX, cy + trackH / 2f, fillPaint)
                canvas.drawRect(
                    thumbX - thumbW / 2f,
                    cy - thumbH / 2f,
                    thumbX + thumbW / 2f,
                    cy + thumbH / 2f,
                    thumbPaint
                )
            }

            private fun updateFromTouch(x: Float) {
                val left = padH
                val right = (width - padH).coerceAtLeast(left + 1f)
                val frac = ((x - left) / (right - left)).coerceIn(0f, 1f)
                val next = min + (safeMax - min) * frac
                if (abs(next - current) > 0.0005f) {
                    current = next
                    val bucket = kotlin.math.floor((current / tickStep).toDouble()).toInt()
                    if (bucket != lastTickBucket) {
                        lastTickBucket = bucket
                        Haptics.tick(this)
                    }
                    valueTv.text = valueFormatter(current)
                    invalidate()
                    onChanged(current)
                }
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        parent?.requestDisallowInterceptTouchEvent(true)
                        updateFromTouch(event.x)
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        parent?.requestDisallowInterceptTouchEvent(true)
                        updateFromTouch(event.x)
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        parent?.requestDisallowInterceptTouchEvent(false)
                        onChangeFinished?.invoke(current)
                        return true
                    }
                }
                return super.onTouchEvent(event)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f)
        }

        row.addView(sliderView)
        row.addView(valueTv)
        if (resetValue != null) {
            val clampedReset = resetValue.coerceIn(min, safeMax)
            row.addView(TextView(context).apply {
                text = "↺"
                contentDescription = L10n.reset
                Ds.applyLabel(this, appearance, palette.sheetInkMuted, 16f)
                minimumWidth = dp(44)
                minimumHeight = dp(Ds.TOUCH_MIN_DP)
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, 0, 0)
                setOnClickListener {
                    Haptics.tick(it)
                    current = clampedReset
                    valueTv.text = valueFormatter(current)
                    sliderView.invalidate()
                    onChanged(current)
                    onChangeFinished?.invoke(current)
                }
            })
        }
        return row
    }

    fun metroInput(
        hintText: String,
        value: String,
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        multiline: Boolean = false,
        password: Boolean = false
    ): EditText = EditText(context).apply {
        hint = hintText
        setText(value)
        Ds.applyBody(this, appearance, palette.sheetInk, 15f)
        setHintTextColor(palette.sheetInkMuted)
        setPadding(dp(12), dp(11), dp(12), dp(11))
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        defaultFocusHighlightEnabled = false
        imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        fun borderDrawable(focused: Boolean) = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (focused) Color.TRANSPARENT else palette.sheetSurface)
            setStroke(dp(1) + 1, if (focused) palette.accent else palette.sheetHairline)
        }
        background = borderDrawable(false)
        setOnFocusChangeListener { _, hasFocus -> background = borderDrawable(hasFocus) }
        if (password) {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            transformationMethod = PasswordTransformationMethod.getInstance()
            isSingleLine = true
        } else if (multiline) {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 4
            maxLines = 9
            isSingleLine = false
        } else {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) }
    }

    fun metroButton(
        label: String,
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        primary: Boolean = false,
        isDanger: Boolean = false,
        compact: Boolean = false,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        val fg = when {
            isDanger -> palette.danger
            primary -> Ds.contrastInkFor(palette.accent)
            else -> palette.sheetInk
        }
        Ds.applyLabel(this, appearance, fg, if (compact) 13f else 14f)
        maxLines = 1
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        if (compact) {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                this,
                10,
                13,
                1,
                TypedValue.COMPLEX_UNIT_SP
            )
        }
        minimumHeight = dp(Ds.TOUCH_MIN_DP)
        gravity = Gravity.CENTER
        setPadding(dp(if (compact) 8 else 18), dp(8), dp(if (compact) 8 else 18), dp(8))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            if (primary) {
                setColor(palette.accent)
            } else {
                setColor(Color.TRANSPARENT)
                setStroke(dp(1) + 1, if (isDanger) palette.danger else palette.sheetInkSecondary)
            }
        }
        setOnClickListener {
            Haptics.confirm(this)
            onClick()
        }
    }

    /**
     * Crash-free vertical drag-to-reorder list using a 2x3 dot handle.
     * Never removes/adds views during ACTION_MOVE (uses pure translationY during drag
     * and commits the new order via post{} after touch release).
     */
    @SuppressLint("ClickableViewAccessibility")
    fun <T> metroDraggableList(
        palette: ResolvedPalette,
        items: List<T>,
        buildContent: (T) -> View,
        buildTrailing: ((T) -> View?)? = null,
        onReordered: (List<T>) -> Unit
    ): LinearLayout {
        val groupBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.sheetInkMuted
            style = Paint.Style.FILL
        }

        val currentItems = items.toMutableList()
        val rowViews = mutableListOf<LinearLayout>()

        currentItems.forEachIndexed { _, item ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(56)
            }
            val content = buildContent(item).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(content)

            buildTrailing?.invoke(item)?.let { row.addView(it) }

            if (currentItems.size > 1) {
                val handle = object : View(context) {
                    override fun onDraw(canvas: Canvas) {
                        super.onDraw(canvas)
                        val cx = width / 2f
                        val cy = height / 2f
                        val dx = dp(3).toFloat()
                        val dy = dp(5).toFloat()
                        val r = dp(1).toFloat().coerceAtLeast(1.5f) * 1.15f
                        for (col in -1..1 step 2) {
                            for (rIdx in -1..1) {
                                canvas.drawCircle(cx + col * dx, cy + rIdx * dy, r, dotPaint)
                            }
                        }
                    }
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(Ds.TOUCH_MIN_DP))
                }

                var startRawY = 0f
                var origSlot = -1
                var curSlot = -1
                var slotH = dp(58).toFloat()
                val visualOrder = mutableListOf<Int>()

                fun applyNeighborTranslations() {
                    visualOrder.forEachIndexed { visualIdx, originalIdx ->
                        if (originalIdx != origSlot) {
                            val targetY = (visualIdx - originalIdx) * slotH
                            rowViews[originalIdx].animate().translationY(targetY).setDuration(110).start()
                        }
                    }
                }

                handle.setOnTouchListener { v, ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            groupBox.parent?.requestDisallowInterceptTouchEvent(true)
                            origSlot = rowViews.indexOf(row)
                            if (origSlot < 0) return@setOnTouchListener false
                            curSlot = origSlot
                            startRawY = ev.rawY
                            slotH = row.height.coerceAtLeast(dp(56)).toFloat()
                            visualOrder.clear()
                            for (i in rowViews.indices) visualOrder.add(i)
                            row.elevation = dp(8).toFloat()
                            row.alpha = 0.90f
                            row.setBackgroundColor(palette.sheetSurface)
                            Haptics.tick(v)
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (origSlot < 0) return@setOnTouchListener false
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            val minDy = -origSlot * slotH
                            val maxDy = (rowViews.lastIndex - origSlot) * slotH
                            val dy = (ev.rawY - startRawY).coerceIn(minDy, maxDy)
                            row.translationY = dy

                            val desiredSlot = (origSlot + kotlin.math.round(dy / slotH).toInt())
                                .coerceIn(0, rowViews.lastIndex)
                            if (desiredSlot != curSlot) {
                                visualOrder.remove(origSlot)
                                visualOrder.add(desiredSlot, origSlot)
                                curSlot = desiredSlot
                                applyNeighborTranslations()
                                Haptics.tick(v)
                            }
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                            groupBox.parent?.requestDisallowInterceptTouchEvent(false)
                            if (origSlot < 0) return@setOnTouchListener false
                            val changed = curSlot != origSlot && visualOrder.size == rowViews.size
                            val finalOrder = visualOrder.toList()
                            row.elevation = 0f
                            row.alpha = 1f
                            row.setBackgroundColor(Color.TRANSPARENT)
                            origSlot = -1
                            curSlot = -1

                            if (changed) {
                                groupBox.post {
                                    val newRows = finalOrder.map { rowViews[it] }
                                    val newItems = finalOrder.map { currentItems[it] }
                                    rowViews.clear()
                                    rowViews.addAll(newRows)
                                    currentItems.clear()
                                    currentItems.addAll(newItems)
                                    groupBox.removeAllViews()
                                    rowViews.forEach { rv ->
                                        rv.animate().cancel()
                                        rv.translationY = 0f
                                        groupBox.addView(rv)
                                    }
                                    onReordered(currentItems.toList())
                                }
                            } else {
                                rowViews.forEach { rv ->
                                    rv.animate().translationY(0f).setDuration(120).start()
                                }
                            }
                            true
                        }
                        else -> false
                    }
                }
                row.addView(handle)
            }

            rowViews.add(row)
            groupBox.addView(row)
        }
        return groupBox
    }

    private class MaxHeightScrollView(context: Context, var maxH: Int) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val hMode = MeasureSpec.getMode(heightMeasureSpec)
            val hSize = MeasureSpec.getSize(heightMeasureSpec)
            val capped = if (hMode == MeasureSpec.UNSPECIFIED) {
                MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST)
            } else {
                MeasureSpec.makeMeasureSpec(minOf(hSize, maxH), hMode)
            }
            super.onMeasure(widthMeasureSpec, capped)
        }
    }

    /** Vertical ScrollView inside ViewPager2: claims vertical drags immediately so scrolling never stalls. */
    private class PivotPageScrollView(context: Context) : ScrollView(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var startX = 0f
        private var startY = 0f
        private var verticalLocked = false

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = ev.x
                    startY = ev.y
                    verticalLocked = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = abs(ev.x - startX)
                    val dy = abs(ev.y - startY)
                    if (!verticalLocked && dy > slop * 0.5f && dy >= dx) {
                        verticalLocked = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    verticalLocked = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            return super.dispatchTouchEvent(ev)
        }
    }

    /** Horizontal strip inside PivotPageScrollView + ViewPager2: never steals vertical scroll gestures. */
    private class SmartHorizontalScrollView(context: Context) : HorizontalScrollView(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var startX = 0f
        private var startY = 0f

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = ev.x
                    startY = ev.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - startX
                    val dy = ev.y - startY
                    if (abs(dx) > slop && abs(dx) > abs(dy) * 1.25f) {
                        val dir = if (dx < 0) 1 else -1
                        if (canScrollHorizontally(dir)) {
                            parent?.requestDisallowInterceptTouchEvent(true)
                        }
                    } else if (abs(dy) > slop && abs(dy) > abs(dx)) {
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            return super.dispatchTouchEvent(ev)
        }
    }
}
