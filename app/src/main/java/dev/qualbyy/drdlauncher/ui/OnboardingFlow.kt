package dev.qualbyy.drdlauncher.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dev.qualbyy.drdlauncher.data.AppEntry
import dev.qualbyy.drdlauncher.data.ContrastMode
import dev.qualbyy.drdlauncher.data.FontProfile
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.ScrollDirection
import dev.qualbyy.drdlauncher.data.SurfaceStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * 4-step Typographic Metro first-run onboarding flow matching Apertura's Settings Hub:
 * 1) Font, Accent & Surface with live open-frame preview
 * 2) Wallpaper & Contrast
 * 3) Favorite Apps picker (48dp rows)
 * 4) Gestures, optional BYOK AI key & Set Default Launcher
 */
class OnboardingFlow(
    private val context: Context,
    private val container: FrameLayout,
    private val store: LauncherStore,
    private val scope: CoroutineScope,
    private val appsProvider: () -> List<AppEntry>,
    private val onPickPhoto: ((Uri) -> Unit) -> Unit,
    private val onPickFont: ((Uri) -> Unit) -> Unit,
    private val onWallpaperChanged: () -> Unit,
    private val onAppearanceChanged: () -> Unit,
    private val onFinished: () -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    private var step = 0
    private var lastSafeTopPx = 0
    private var lastSafeBottomPx = 0
    private var appearance = store.getAppearance()
    private val selectedPins = store.getPinnedPackages().toMutableSet()
    private var pendingApiKey: String? = null
    private val ui = SheetSurface(context, container)

    fun start(safeTopPx: Int, safeBottomPx: Int) {
        step = 0
        lastSafeTopPx = safeTopPx
        lastSafeBottomPx = safeBottomPx
        appearance = store.getAppearance()
        renderStep()
        container.alpha = 0f
        container.visibility = View.VISIBLE
        container.animate().alpha(1f).setDuration(220).start()
    }

    fun handleBack(): Boolean {
        if (container.visibility != View.VISIBLE) return false
        if (step > 0) {
            step--
            renderStep()
            return true
        }
        if (store.isOnboardingDone()) {
            close()
            return true
        }
        return false
    }

    private fun flushApiKey() {
        val key = pendingApiKey ?: return
        pendingApiKey = null
        val cur = store.getAiConfig()
        if (cur.apiKey != key.trim()) {
            store.saveAiConfig(cur.copy(apiKey = key))
        }
    }

    private fun close() {
        flushApiKey()
        context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(container.windowToken, 0)
        store.setOnboardingDone(true)
        container.animate().alpha(0f).setDuration(180).withEndAction {
            container.removeAllViews()
            container.visibility = View.GONE
            onFinished()
        }.start()
    }

    private fun renderStep() {
        context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(container.windowToken, 0)
        container.removeAllViews()
        val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.sheetBg)
            isClickable = true
            isFocusable = true
            setPadding(
                dp(Ds.SPACE_LG),
                lastSafeTopPx + dp(10),
                dp(Ds.SPACE_LG),
                lastSafeBottomPx + dp(16)
            )
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(
                dp(Ds.SPACE_LG),
                lastSafeTopPx + dp(10),
                dp(Ds.SPACE_LG),
                max(lastSafeBottomPx + dp(16), ime.bottom + dp(12))
            )
            insets
        }

        // Metro top bar: APERTURA · 01 / 04 + пропустить
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(TextView(context).apply {
            text = "APERTURA · 0${step + 1} / 04"
            Ds.applyKicker(this, appearance, palette.sheetInkMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(context).apply {
            text = L10n.t("пропустить", "skip", "omitir", "überspringen", "passer", "跳过")
            Ds.applyLabel(this, appearance, palette.sheetInkMuted)
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener {
                Haptics.tick(this)
                close()
            }
        })
        root.addView(topBar)

        // Step progress hairline bar
        val progressTrack = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(2)
            ).apply { bottomMargin = dp(10) }
        }
        for (i in 0..3) {
            progressTrack.addView(View(context).apply {
                setBackgroundColor(if (i <= step) palette.accent else palette.sheetHairline)
                layoutParams = LinearLayout.LayoutParams(0, dp(2), 1f)
                    .apply { if (i < 3) marginEnd = dp(4) }
            })
        }
        root.addView(progressTrack)

        val bodyScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                .apply { topMargin = dp(4); bottomMargin = dp(12) }
        }
        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        when (step) {
            0 -> buildStepStyle(body, palette)
            1 -> buildStepWallpaper(body, palette)
            2 -> buildStepApps(body, palette)
            else -> buildStepFinish(body, palette)
        }
        bodyScroll.addView(body)
        root.addView(bodyScroll)

        // Bottom sharp Metro navigation
        val nav = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (step > 0) {
            nav.addView(ui.metroButton(L10n.t("назад", "back", "atrás", "zurück", "retour", "返回"), palette, appearance, primary = false) {
                step--
                renderStep()
            })
        }
        nav.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        nav.addView(ui.metroButton(if (step < 3) L10n.t("далее", "next", "siguiente", "weiter", "suivant", "下一步") else L10n.t("начать", "start", "empezar", "starten", "commencer", "开始"), palette, appearance, primary = true) {
            if (step == 2) {
                store.setPinnedPackages(selectedPins.toList())
            }
            if (step < 3) {
                step++
                renderStep()
            } else {
                close()
            }
        })
        root.addView(nav)
        container.addView(root)
        ViewCompat.requestApplyInsets(root)
    }

    private fun buildStepStyle(body: LinearLayout, palette: ResolvedPalette) {
        body.addView(TextView(context).apply {
            text = L10n.tabStyle
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
        })
        body.addView(TextView(context).apply {
            text = L10n.t(
                "шрифт, акцент и поверхность — единый язык для всего лаунчера и виджетов",
                "font, accent and surface — one cohesive visual language across launcher & widgets"
            )
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(4), 0, dp(16))
        })

        // Sharp 0dp live open preview frame over real blurred wallpaper
        val previewBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.TRANSPARENT)
                setStroke(1, palette.sheetHairline)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }
        val miniCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            Ds.applySurface(this, appearance.surfaceStyle, palette, 0)
            if (appearance.surfaceStyle == SurfaceStyle.BORDERLESS) {
                setPadding(0, 0, 0, dp(8))
            } else {
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
        }
        miniCard.addView(TextView(context).apply {
            text = "11:42"
            Ds.applyMetric(this, appearance, palette.inkPrimary, 30f)
        })
        miniCard.addView(TextView(context).apply {
            text = L10n.t("вторник · 47%", "tuesday · 47%", "martes · 47%", "dienstag · 47%", "mardi · 47%", "周二 · 47%")
            Ds.applyBody(this, appearance, palette.inkSecondary, 12f)
        })
        previewBox.addView(miniCard)
        listOf("Telegram", L10n.t("Камера", "Camera"), L10n.t("Музыка", "Music")).forEach { appName ->
            previewBox.addView(TextView(context).apply {
                text = appName
                Ds.applyAppRow(this, appearance, palette.inkPrimary, isHome = true)
                minimumHeight = dp(34)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, 0)
            })
        }
        body.addView(previewBox)

        body.addView(ui.metroSectionLabel(L10n.fontSection, palette, appearance))
        val fonts = FontProfile.entries
        body.addView(
            ui.metroOptionStrip(palette, appearance, fonts.map { it.label }, fonts.indexOf(appearance.fontProfile)) { idx ->
                val chosen = fonts[idx]
                if (chosen == FontProfile.CUSTOM && appearance.customFontPath.isBlank()) {
                    onPickFont { uri ->
                        scope.launch {
                            val p = withContext(Dispatchers.IO) { store.importFont(uri) }
                            if (p != null) {
                                appearance = appearance.copy(fontProfile = FontProfile.CUSTOM, customFontPath = p)
                                store.saveAppearance(appearance)
                                onAppearanceChanged()
                                renderStep()
                            } else {
                                MetroNotice.show(L10n.t("не удалось прочитать .ttf/.otf", "failed to read .ttf/.otf"))
                            }
                        }
                    }
                } else {
                    appearance = appearance.copy(fontProfile = chosen)
                    store.saveAppearance(appearance)
                    onAppearanceChanged()
                    renderStep()
                }
            }
        )

        body.addView(ui.metroSectionLabel(L10n.accentSection, palette, appearance))
        body.addView(
            ui.metroAccentPicker(palette, appearance, appearance.accentPreset) { preset ->
                appearance = appearance.copy(accentPreset = preset)
                store.saveAppearance(appearance)
                onAppearanceChanged()
                renderStep()
            }
        )

        body.addView(ui.metroSectionLabel(L10n.t("мини-виджеты", "mini widgets"), palette, appearance))
        val surfaces = SurfaceStyle.entries
        body.addView(
            ui.metroOptionStrip(palette, appearance, surfaces.map { it.label.lowercase() }, surfaces.indexOf(appearance.surfaceStyle)) { idx ->
                appearance = appearance.copy(surfaceStyle = surfaces[idx])
                store.saveAppearance(appearance)
                onAppearanceChanged()
                renderStep()
            }
        )

        body.addView(ui.metroSectionLabel(L10n.t("прокрутка виджетов", "widget scroll"), palette, appearance))
        val scrolls = ScrollDirection.entries
        body.addView(
            ui.metroOptionStrip(palette, appearance, scrolls.map { it.label.lowercase() }, scrolls.indexOf(appearance.scrollDirection)) { idx ->
                appearance = appearance.copy(scrollDirection = scrolls[idx])
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        )
    }

    private fun buildStepWallpaper(body: LinearLayout, palette: ResolvedPalette) {
        body.addView(TextView(context).apply {
            text = L10n.tabWallpaper
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
        })
        body.addView(TextView(context).apply {
            text = L10n.t(
                "лаунчер сам считывает яркость твоих обоев и подстраивает контраст текста",
                "the launcher reads your wallpaper brightness and adapts text contrast automatically"
            )
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(4), 0, dp(16))
        })

        body.addView(
            ui.metroRow(palette, appearance, L10n.t("выбрать своё фото", "choose custom photo"), L10n.t("открыть галерею", "open gallery")) {
                onPickPhoto { uri ->
                    scope.launch {
                        val path = withContext(Dispatchers.IO) { store.importImage(uri, "wall") }
                        if (path != null) {
                            val cur = store.getWallpaperConfig()
                            store.saveWallpaperConfig(cur.copy(customImagePath = path))
                            onWallpaperChanged()
                            renderStep()
                        }
                    }
                }
            }
        )
        body.addView(
            ui.metroRow(palette, appearance, L10n.t("системные обои", "system wallpaper"), L10n.t("живой параллакс рабочего стола", "live desktop parallax")) {
                val cur = store.getWallpaperConfig()
                store.saveWallpaperConfig(cur.copy(customImagePath = ""))
                onWallpaperChanged()
                renderStep()
            }
        )

        body.addView(ui.metroSectionLabel(L10n.contrastSection, palette, appearance))
        val contrasts = ContrastMode.entries
        body.addView(
            ui.metroOptionStrip(palette, appearance, contrasts.map { it.label.lowercase() }, contrasts.indexOf(appearance.contrastMode)) { idx ->
                appearance = appearance.copy(contrastMode = contrasts[idx])
                store.saveAppearance(appearance)
                onAppearanceChanged()
                renderStep()
            }
        )
    }

    private fun buildStepApps(body: LinearLayout, palette: ResolvedPalette) {
        body.addView(TextView(context).apply {
            text = L10n.appsTitle
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
        })
        val counter = TextView(context).apply {
            text = L10n.t("выбери 3–6 главных для экрана · выбрано: ${selectedPins.size}", "pick 3–6 favorite apps · selected: ${selectedPins.size}")
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(4), 0, dp(14))
        }
        body.addView(counter)

        val search = ui.metroInput(L10n.t("поиск...", "search..."), "", palette, appearance)
        body.addView(search)

        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)

        fun renderList(q: String) {
            listBox.removeAllViews()
            val allApps = appsProvider()
            val query = q.trim().lowercase()
            val filtered = if (query.isEmpty()) allApps
            else allApps.filter { it.label.lowercase().contains(query) }

            filtered.forEach { app ->
                var checked = app.key in selectedPins || (app.userSerial == 0L && app.packageName in selectedPins)
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(Ds.TOUCH_MIN_DP)
                    setPadding(0, dp(8), 0, dp(8))
                }
                val labelTv = TextView(context).apply {
                    text = if (app.isWorkProfile) Ds.withWorkBadge(context, app.label, palette.sheetInk) else app.label
                    Ds.applyAppRow(this, appearance, if (checked) palette.sheetInk else palette.sheetInkSecondary)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val markTv = TextView(context).apply {
                    text = if (checked) "✓" else "+"
                    Ds.applyLabel(this, appearance, if (checked) palette.accent else palette.sheetInkMuted, 16f)
                }
                row.addView(labelTv)
                row.addView(markTv)
                row.setOnClickListener {
                    Haptics.tick(it)
                    if (checked) {
                        selectedPins.remove(app.key)
                        if (app.userSerial == 0L) selectedPins.remove(app.packageName)
                        checked = false
                    } else {
                        selectedPins.add(app.key)
                        checked = true
                    }
                    labelTv.setTextColor(if (checked) palette.sheetInk else palette.sheetInkSecondary)
                    markTv.text = if (checked) "✓" else "+"
                    markTv.setTextColor(if (checked) palette.accent else palette.sheetInkMuted)
                    counter.text = L10n.t("выбери 3–6 главных для экрана · выбрано: ${selectedPins.size}", "pick 3–6 favorite apps · selected: ${selectedPins.size}")
                }
                listBox.addView(row)
            }
        }
        renderList("")

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderList(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun buildStepFinish(body: LinearLayout, palette: ResolvedPalette) {
        body.addView(TextView(context).apply {
            text = L10n.t("старт", "ready", "listo", "fertig", "prêt", "开始")
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
        })
        body.addView(TextView(context).apply {
            text = L10n.t("ничего лишнего на экране — всё управление на жестах", "clean home screen — everything works with gestures")
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(4), 0, dp(14))
        })

        val isVert = appearance.scrollDirection == ScrollDirection.VERTICAL
        val gestures = listOf(
            (if (isVert) L10n.t("свайп вправо", "swipe right") else L10n.t("свайп вверх", "swipe up")) to L10n.t("все приложения и поиск", "all apps & search"),
            (if (isVert) L10n.t("свайп влево / удержание", "swipe left / hold") else L10n.t("свайп вниз / удержание", "swipe down / hold")) to L10n.t("меню настроек Apertura", "Apertura settings menu"),
            (if (isVert) L10n.t("свайп вверх / вниз", "swipe up / down") else L10n.t("свайп влево / вправо", "swipe left / right")) to L10n.t("полноэкранные виджеты", "fullscreen widgets"),
            L10n.t("двойной тап", "double tap") to L10n.t("быстрый AI-экран", "quick AI screen")
        )
        gestures.forEach { (g, desc) ->
            body.addView(ui.metroRow(palette, appearance, g, desc) {})
        }

        body.addView(ui.metroSectionLabel(L10n.t("ai-ключ (необязательно сейчас)", "ai api key (optional)"), palette, appearance))
        val keyInput = ui.metroInput(
            "OpenRouter / OpenAI / Gemini API key",
            pendingApiKey ?: store.getAiConfig().apiKey,
            palette,
            appearance,
            password = true
        )
        keyInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                pendingApiKey = s?.toString() ?: ""
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        val prevFocusListener = keyInput.onFocusChangeListener
        keyInput.setOnFocusChangeListener { v, hasFocus ->
            prevFocusListener?.onFocusChange(v, hasFocus)
            if (!hasFocus) flushApiKey()
        }
        body.addView(keyInput)

        body.addView(
            ui.metroRow(palette, appearance, L10n.t("лаунчер по умолчанию", "default launcher"), L10n.t("выбрать Apertura в системе →", "select Apertura in system →")) {
                runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            }
        )
    }
}
