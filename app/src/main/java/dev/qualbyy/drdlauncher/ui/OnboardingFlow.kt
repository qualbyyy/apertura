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
import android.widget.Toast
import dev.qualbyy.drdlauncher.data.AppEntry
import dev.qualbyy.drdlauncher.data.ContrastMode
import dev.qualbyy.drdlauncher.data.FontProfile
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.ScrollDirection
import dev.qualbyy.drdlauncher.data.SurfaceStyle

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
            text = "пропустить"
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
            nav.addView(ui.metroButton("назад", palette, appearance, primary = false) {
                step--
                renderStep()
            })
        }
        nav.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        nav.addView(ui.metroButton(if (step < 3) "далее" else "начать", palette, appearance, primary = true) {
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
    }

    private fun buildStepStyle(body: LinearLayout, palette: ResolvedPalette) {
        body.addView(TextView(context).apply {
            text = "стиль"
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
        })
        body.addView(TextView(context).apply {
            text = "шрифт, акцент и поверхность — единый язык для всего лаунчера и виджетов"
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
            text = "вторник · 47%"
            Ds.applyBody(this, appearance, palette.inkSecondary, 12f)
        })
        previewBox.addView(miniCard)
        listOf("Telegram", "Камера", "Музыка").forEach { appName ->
            previewBox.addView(TextView(context).apply {
                text = appName
                Ds.applyAppRow(this, appearance, palette.inkPrimary, isHome = true)
                minimumHeight = dp(34)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, 0)
            })
        }
        body.addView(previewBox)

        body.addView(ui.metroSectionLabel("шрифт", palette, appearance))
        val fonts = FontProfile.entries
        body.addView(
            ui.metroOptionStrip(palette, appearance, fonts.map { it.label }, fonts.indexOf(appearance.fontProfile)) { idx ->
                val chosen = fonts[idx]
                if (chosen == FontProfile.CUSTOM && appearance.customFontPath.isBlank()) {
                    onPickFont { uri ->
                        val p = store.importFont(uri)
                        if (p != null) {
                            appearance = appearance.copy(fontProfile = FontProfile.CUSTOM, customFontPath = p)
                            store.saveAppearance(appearance)
                            onAppearanceChanged()
                            renderStep()
                        } else {
                            Toast.makeText(context, "не удалось прочитать .ttf/.otf", Toast.LENGTH_SHORT).show()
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

        body.addView(ui.metroSectionLabel("акцент", palette, appearance))
        body.addView(
            ui.metroAccentPicker(palette, appearance, appearance.accentPreset) { preset ->
                appearance = appearance.copy(accentPreset = preset)
                store.saveAppearance(appearance)
                onAppearanceChanged()
                renderStep()
            }
        )

        body.addView(ui.metroSectionLabel("мини-виджеты", palette, appearance))
        val surfaces = SurfaceStyle.entries
        body.addView(
            ui.metroOptionStrip(palette, appearance, surfaces.map { it.label.lowercase() }, surfaces.indexOf(appearance.surfaceStyle)) { idx ->
                appearance = appearance.copy(surfaceStyle = surfaces[idx])
                store.saveAppearance(appearance)
                onAppearanceChanged()
                renderStep()
            }
        )

        body.addView(ui.metroSectionLabel("прокрутка виджетов", palette, appearance))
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
            text = "обои"
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
        })
        body.addView(TextView(context).apply {
            text = "лаунчер сам считывает яркость твоих обоев и подстраивает контраст текста"
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(4), 0, dp(16))
        })

        body.addView(
            ui.metroRow(palette, appearance, "выбрать своё фото", "открыть галерею") {
                onPickPhoto { uri ->
                    val path = store.importImage(uri, "wall")
                    if (path != null) {
                        val cur = store.getWallpaperConfig()
                        store.saveWallpaperConfig(cur.copy(customImagePath = path))
                        onWallpaperChanged()
                        renderStep()
                    }
                }
            }
        )
        body.addView(
            ui.metroRow(palette, appearance, "системные обои", "живой параллакс рабочего стола") {
                val cur = store.getWallpaperConfig()
                store.saveWallpaperConfig(cur.copy(customImagePath = ""))
                onWallpaperChanged()
                renderStep()
            }
        )

        body.addView(ui.metroSectionLabel("контраст текста", palette, appearance))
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
            text = "приложения"
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
        })
        val counter = TextView(context).apply {
            text = "выбери 3–6 главных для экрана · выбрано: ${selectedPins.size}"
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(4), 0, dp(14))
        }
        body.addView(counter)

        val search = ui.metroInput("поиск...", "", palette, appearance)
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
                val checked = app.packageName in selectedPins
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(Ds.TOUCH_MIN_DP)
                    setPadding(0, dp(8), 0, dp(8))
                }
                row.addView(TextView(context).apply {
                    text = app.label
                    Ds.applyAppRow(this, appearance, if (checked) palette.sheetInk else palette.sheetInkSecondary)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(TextView(context).apply {
                    text = if (checked) "✓" else "+"
                    Ds.applyLabel(this, appearance, if (checked) palette.accent else palette.sheetInkMuted, 16f)
                })
                row.setOnClickListener {
                    Haptics.tick(it)
                    if (app.packageName in selectedPins) selectedPins.remove(app.packageName)
                    else selectedPins.add(app.packageName)
                    counter.text = "выбери 3–6 главных для экрана · выбрано: ${selectedPins.size}"
                    renderList(search.text.toString())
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
            text = "старт"
            Ds.applyPageTitle(this, appearance, palette.sheetInk)
        })
        body.addView(TextView(context).apply {
            text = "ничего лишнего на экране — всё управление на жестах"
            Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
            setPadding(0, dp(4), 0, dp(14))
        })

        val isVert = appearance.scrollDirection == ScrollDirection.VERTICAL
        val gestures = listOf(
            (if (isVert) "свайп вправо" else "свайп вверх") to "все приложения и поиск",
            (if (isVert) "свайп влево / удержание" else "свайп вниз / удержание") to "меню настроек Apertura",
            (if (isVert) "свайп вверх / вниз" else "свайп влево / вправо") to "полноэкранные виджеты",
            "двойной тап" to "быстрый AI-экран"
        )
        gestures.forEach { (g, desc) ->
            body.addView(ui.metroRow(palette, appearance, g, desc) {})
        }

        body.addView(ui.metroSectionLabel("ai-ключ (необязательно сейчас)", palette, appearance))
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
        keyInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) flushApiKey()
        }
        body.addView(keyInput)

        body.addView(
            ui.metroRow(palette, appearance, "лаунчер по умолчанию", "выбрать Apertura в системе →") {
                runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            }
        )
    }
}
