package dev.qualbyy.drdlauncher.ui

import android.appwidget.AppWidgetProviderInfo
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
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.qualbyy.drdlauncher.data.AiClient
import dev.qualbyy.drdlauncher.data.AiConfig
import dev.qualbyy.drdlauncher.data.AiIconPreset
import dev.qualbyy.drdlauncher.data.AperturaNotificationService
import dev.qualbyy.drdlauncher.data.AppEntry
import dev.qualbyy.drdlauncher.data.AppFolder
import dev.qualbyy.drdlauncher.data.AppIconMode
import dev.qualbyy.drdlauncher.data.AppIconOverride
import dev.qualbyy.drdlauncher.data.AppIconOverrideMode
import dev.qualbyy.drdlauncher.data.AppIconPosition
import dev.qualbyy.drdlauncher.data.AppLanguage
import dev.qualbyy.drdlauncher.data.AppShortcutItem
import dev.qualbyy.drdlauncher.data.AppTextScale
import dev.qualbyy.drdlauncher.data.BatteryFillSide
import dev.qualbyy.drdlauncher.data.ContextMode
import dev.qualbyy.drdlauncher.data.ContrastMode
import dev.qualbyy.drdlauncher.data.DoubleTapAction
import dev.qualbyy.drdlauncher.data.FolderPreviewMode
import dev.qualbyy.drdlauncher.data.FontProfile
import dev.qualbyy.drdlauncher.data.HapticStrength
import dev.qualbyy.drdlauncher.data.HomeAlignment
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.NotificationBadgeStyle
import dev.qualbyy.drdlauncher.data.OnlineIconPack
import dev.qualbyy.drdlauncher.data.ScrollDirection
import dev.qualbyy.drdlauncher.data.SmartSearch
import dev.qualbyy.drdlauncher.data.SurfaceStyle
import dev.qualbyy.drdlauncher.data.SwipeDownAction
import dev.qualbyy.drdlauncher.data.WeatherRepository
import dev.qualbyy.drdlauncher.data.WidgetAlign
import dev.qualbyy.drdlauncher.data.WidgetItem
import dev.qualbyy.drdlauncher.data.WidgetKind
import dev.qualbyy.drdlauncher.data.WidgetPlacement
import dev.qualbyy.drdlauncher.data.WidgetSpan
import dev.qualbyy.drdlauncher.widget.WidgetRenderer
import dev.qualbyy.drdlauncher.widget.WidgetTemplates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale


internal fun OverlaySheetHost.presentWidgetStudio(
    store: LauncherStore,
    aiClient: AiClient,
    scope: CoroutineScope,
    renderer: WidgetRenderer,
    installedApps: List<AppEntry>,
    existing: WidgetItem?,
    weatherRepo: WeatherRepository? = null,
    onRequestLocation: (((Boolean) -> Unit) -> Unit)? = null,
    onPickPhoto: ((Uri) -> Unit) -> Unit,
    onPickTextFile: ((Uri) -> Unit) -> Unit,
    onExportHtml: (fileName: String, html: String) -> Unit,
    onSaved: () -> Unit,
    defaultPlacement: WidgetPlacement = WidgetPlacement.FULLSCREEN,
    push: Boolean = false,
    onPickSystemWidget: (((Int, String) -> Unit) -> Unit)? = null,
    onDeleteSystemWidget: ((Int) -> Unit)? = null
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)

    val studioRoot = FrameLayout(context)
    val scroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }
    val box = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(Ds.SPACE_LG), dp(4), dp(Ds.SPACE_LG), dp(24))
    }
    scroll.addView(box)
    studioRoot.addView(scroll)

    var selectedPlacement = existing?.placement ?: defaultPlacement
    var selectedKind = existing?.kind ?: WidgetKind.HTML_CUSTOM
    var selectedImagePath = existing?.imagePath ?: ""
    var selectedAlign = existing?.align ?: WidgetAlign.CENTER_LEFT
    var selectedScale = existing?.scale ?: 1.0f
    var selectedShowCover = existing?.showCover ?: true
    var selectedTapAppPackage = existing?.tapAppPackage ?: ""
    var selectedSpanCols = existing?.effectiveCols ?: 2
    var selectedSpanRows = existing?.effectiveRows ?: 2
    var selectedAppWidgetId = existing?.appWidgetId ?: -1
    var selectedBatterySide = existing?.batteryFillSide ?: BatteryFillSide.RIGHT
    var selectedFolderCols = existing?.folderColumns ?: 2
    var selectedFolderExpandable = existing?.folderExpandable ?: true
    var selectedFolderPreview = existing?.folderPreviewMode ?: FolderPreviewMode.PREVIEW_LIST
    var selectedFolderIcon = existing?.folderIcon ?: ""
    var selectedWeatherCity = existing?.weatherCity ?: ""
    var selectedWeatherLat = existing?.weatherLat ?: Double.NaN
    var selectedWeatherLon = existing?.weatherLon ?: Double.NaN
    var selectedWeatherUseLoc = existing?.weatherUseLocation ?: false
    val selectedAppGridPkgs = (existing?.takeIf { it.kind == WidgetKind.APP_GRID }?.body ?: "")
        .split(",").map { it.trim() }.filter { it.isNotBlank() }.toMutableSet()
    val initialAppWidgetId = existing?.appWidgetId ?: -1
    val initialImagePath = existing?.imagePath ?: ""
    var studioCommitted = false
    var activeAiJob: Job? = null
    var previewDebounceJob: Job? = null
    var studioClosed = false

    fun previewHeightPx(): Int = dp(if (selectedPlacement == WidgetPlacement.FULLSCREEN) 210 else 152)

    // Sharp 0dp Metro live preview frame
    val previewFrame = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.TRANSPARENT)
            setStroke(1, palette.sheetHairline)
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            previewHeightPx()
        ).apply { bottomMargin = dp(8) }
    }

    val titleInput = sheet.metroInput(L10n.t("название виджета", "widget title"), existing?.title ?: "", palette, appearance)
    val bodyInput = sheet.metroInput(
        L10n.t("текст или минуты", "text or minutes"),
        if (existing?.kind == WidgetKind.TIMER) existing.subtitle else existing?.body ?: "",
        palette,
        appearance
    )
    val captionInput = sheet.metroInput(L10n.t("подпись на фото (необязательно)", "photo caption (optional)"), existing?.body ?: "", palette, appearance)
    val codeInput = sheet.metroInput(
        L10n.t("html/css/js (используй var(--drd-*))", "html/css/js (use var(--drd-*))"),
        existing?.htmlCode?.ifBlank { WidgetTemplates.SWISS_CLOCK } ?: WidgetTemplates.SWISS_CLOCK,
        palette,
        appearance,
        multiline = true
    ).apply {
        typeface = FontManager.mono(context)
        textSize = 12f
    }

    fun buildDraftItem(): WidgetItem {
        val rawBody = when (selectedKind) {
            WidgetKind.PHOTO -> captionInput.text.toString().trim()
            WidgetKind.TIMER -> ""
            WidgetKind.APP_GRID -> selectedAppGridPkgs.joinToString(",")
            else -> bodyInput.text.toString().trim()
        }
        return WidgetItem(
            id = existing?.id ?: java.util.UUID.randomUUID().toString().take(8),
            title = titleInput.text.toString().trim().ifBlank { selectedKind.label },
            placement = selectedPlacement,
            kind = selectedKind,
            modes = existing?.modes ?: setOf(ContextMode.MORNING, ContextMode.FOCUS, ContextMode.NIGHT),
            subtitle = if (selectedKind == WidgetKind.TIMER) bodyInput.text.toString().trim().ifBlank { "25" } else "",
            body = rawBody,
            accentHex = existing?.accentHex ?: "#F6F6F3",
            htmlCode = if (selectedKind == WidgetKind.HTML_CUSTOM) codeInput.text.toString() else "",
            imagePath = if (selectedKind == WidgetKind.PHOTO) selectedImagePath else "",
            align = selectedAlign,
            scale = selectedScale.coerceIn(0.50f, 2.20f),
            showCover = selectedShowCover,
            tapAppPackage = selectedTapAppPackage,
            span = WidgetSpan.fromDimensions(selectedSpanCols, selectedSpanRows),
            spanCols = selectedSpanCols,
            spanRows = selectedSpanRows,
            appWidgetId = if (selectedKind == WidgetKind.SYSTEM_WIDGET) selectedAppWidgetId else -1,
            batteryFillSide = selectedBatterySide,
            folderColumns = selectedFolderCols,
            folderExpandable = selectedFolderExpandable,
            folderPreviewMode = selectedFolderPreview,
            folderIcon = selectedFolderIcon,
            weatherCity = selectedWeatherCity,
            weatherLat = selectedWeatherLat,
            weatherLon = selectedWeatherLon,
            weatherUseLocation = selectedWeatherUseLoc
        )
    }

    fun refreshPreview() {
        if (studioClosed) return
        val targetH = previewHeightPx()
        if (previewFrame.layoutParams.height != targetH) {
            previewFrame.layoutParams = (previewFrame.layoutParams as LinearLayout.LayoutParams).apply {
                height = targetH
            }
        }
        renderer.destroyWebViews(previewFrame)
        previewFrame.removeAllViews()
        val draft = buildDraftItem()
        val rendered = renderer.buildView(draft, isPreview = true)
        previewFrame.addView(
            rendered,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    val liveTextWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) {
            if (selectedKind != WidgetKind.HTML_CUSTOM) refreshPreview()
        }
    }
    titleInput.addTextChangedListener(liveTextWatcher)
    bodyInput.addTextChangedListener(liveTextWatcher)
    captionInput.addTextChangedListener(liveTextWatcher)

    val spanSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val dimOpts = listOf(1, 2, 3, 4)
    spanSection.addView(sheet.metroSectionLabel(L10n.t("ширина в сетке (1–4)", "grid width (1–4)"), palette, appearance))
    spanSection.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            dimOpts.map { "$it" },
            dimOpts.indexOf(selectedSpanCols).coerceAtLeast(0)
        ) { idx ->
            selectedSpanCols = dimOpts[idx]
            refreshPreview()
        }
    )
    spanSection.addView(sheet.metroSectionLabel(L10n.t("высота в сетке (1–4)", "grid height (1–4)"), palette, appearance))
    spanSection.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            dimOpts.map { "$it" },
            dimOpts.indexOf(selectedSpanRows).coerceAtLeast(0)
        ) { idx ->
            selectedSpanRows = dimOpts[idx]
            refreshPreview()
        }
    )

    val placements = listOf(
        WidgetPlacement.FULLSCREEN to L10n.t("полноэкранный", "fullscreen"),
        WidgetPlacement.MINI to L10n.t("главная (мини)", "home (mini)"),
        WidgetPlacement.BOARD to L10n.t("экран виджетов", "widget board")
    )
    val placementSeg = sheet.metroOptionStrip(
        palette,
        appearance,
        placements.map { it.second },
        placements.indexOfFirst { it.first == selectedPlacement }.coerceAtLeast(0)
    ) { idx ->
        selectedPlacement = placements[idx].first
        spanSection.visibility = if (selectedPlacement == WidgetPlacement.FULLSCREEN) View.GONE else View.VISIBLE
        refreshPreview()
    }
    spanSection.visibility = if (selectedPlacement == WidgetPlacement.FULLSCREEN) View.GONE else View.VISIBLE

    val layoutSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val aligns = WidgetAlign.entries
    layoutSection.addView(sheet.metroSectionLabel(L10n.t("положение", "alignment"), palette, appearance))
    layoutSection.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            aligns.map { it.label },
            aligns.indexOf(selectedAlign)
        ) { idx ->
            selectedAlign = aligns[idx]
            refreshPreview()
        }
    )
    layoutSection.addView(sheet.metroSectionLabel(L10n.t("масштаб", "scale"), palette, appearance))
    layoutSection.addView(
        sheet.metroSlider(
            palette = palette,
            appearance = appearance,
            min = 0.50f,
            max = 2.20f,
            initial = selectedScale,
            tickStep = 0.10f,
            resetValue = 1.0f,
            onChangeFinished = { nextScale ->
                previewDebounceJob?.cancel()
                selectedScale = nextScale
                refreshPreview()
            }
        ) { nextScale ->
            selectedScale = nextScale
            previewDebounceJob?.cancel()
            previewDebounceJob = scope.launch(Dispatchers.Main) {
                delay(90L)
                refreshPreview()
            }
        }
    )

    fun tapAppDisplayLabel(pkg: String): String {
        if (pkg.isBlank()) return L10n.defaultAction
        return installedApps.firstOrNull { it.key == pkg || it.packageName == pkg }?.label ?: pkg
    }

    var tapActionSubTv: TextView? = null
    var activePickerOverlay: View? = null
    fun closeInlineTapPicker(): Boolean {
        val overlay = activePickerOverlay ?: return false
        activePickerOverlay = null
        studioRoot.removeView(overlay)
        sheet.setTopBackInterceptor(null)
        return true
    }

    fun showInlineTapAppPicker() {
        closeInlineTapPicker()
        val pickerOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.sheetBg)
            isClickable = true
            isFocusable = true
            setPadding(dp(Ds.SPACE_LG), dp(8), dp(Ds.SPACE_LG), dp(16))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(context).apply {
            text = L10n.tapAction
            Ds.applyTitle(this, appearance, palette.sheetInk, 22f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(TextView(context).apply {
            text = L10n.back
            Ds.applyLabel(this, appearance, palette.sheetInkSecondary)
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
            setOnClickListener {
                Haptics.tick(it)
                closeInlineTapPicker()
            }
        })
        pickerOverlay.addView(topRow)

        val searchBox = sheet.metroInput(L10n.t("поиск приложения...", "search app..."), "", palette, appearance)
        pickerOverlay.addView(searchBox)

        val listScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listCol)
        pickerOverlay.addView(listScroll)

        fun renderChoices(query: String) {
            listCol.removeAllViews()
            val q = query.trim()
            if (q.isEmpty()) {
                listCol.addView(sheet.metroRow(palette, appearance, L10n.defaultAction, L10n.t("стандартное действие виджета", "default widget action")) {
                    selectedTapAppPackage = ""
                    tapActionSubTv?.text = tapAppDisplayLabel("")
                    closeInlineTapPicker()
                })
            }
            val filtered = if (q.isEmpty()) installedApps else installedApps.filter {
                SmartSearch.matchesApp(it.label, q) || it.packageName.contains(q, ignoreCase = true)
            }
            filtered.forEach { app ->
                listCol.addView(sheet.metroRow(palette, appearance, app.label) {
                    selectedTapAppPackage = app.key
                    tapActionSubTv?.text = tapAppDisplayLabel(app.key)
                    closeInlineTapPicker()
                }.also { row ->
                    if (app.isWorkProfile) {
                        (row.getChildAt(0) as? TextView)?.text = Ds.withWorkBadge(context, app.label, palette.sheetInk)
                    }
                })
            }
        }
        renderChoices("")
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderChoices(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        activePickerOverlay = pickerOverlay
        studioRoot.addView(pickerOverlay)
        sheet.setTopBackInterceptor { closeInlineTapPicker() }
    }

    val tapActionSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val tapActionRow = sheet.metroRow(
        palette,
        appearance,
        L10n.tapAction,
        tapAppDisplayLabel(selectedTapAppPackage)
    ) { subTv ->
        tapActionSubTv = subTv
        showInlineTapAppPicker()
    }
    tapActionSection.addView(tapActionRow)

    val mediaSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    mediaSection.addView(
        sheet.metroToggleRow(palette, appearance, L10n.t("показывать обложку трека", "show album cover"), selectedShowCover) { on ->
            selectedShowCover = on
            refreshPreview()
        }
    )

    val bodySection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val bodyLabel = sheet.metroSectionLabel(L10n.t("текст", "text"), palette, appearance)
    bodySection.addView(bodyLabel)
    bodySection.addView(bodyInput)

    val photoSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val photoRow = sheet.metroRow(
        palette,
        appearance,
        L10n.t("выбрать фото из галереи", "pick photo from gallery"),
        if (selectedImagePath.isNotBlank()) File(selectedImagePath).name else L10n.t("файл не выбран", "no file selected")
    ) { subTv ->
        onPickPhoto { uri ->
            scope.launch(Dispatchers.Main) {
                val saved = withContext(Dispatchers.IO) { store.importImage(uri, "widget") }
                if (saved != null) {
                    if (selectedImagePath.isNotBlank() && selectedImagePath != initialImagePath && selectedImagePath != saved) {
                        runCatching { File(selectedImagePath).delete() }
                    }
                    selectedImagePath = saved
                    subTv?.text = File(saved).name
                    refreshPreview()
                }
            }
        }
    }
    photoSection.addView(sheet.metroSectionLabel(L10n.t("фотография", "photo"), palette, appearance))
    photoSection.addView(photoRow)
    photoSection.addView(captionInput)

    val sysWidgetSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val sysWidgetRow = sheet.metroRow(
        palette,
        appearance,
        L10n.t("выбрать системный виджет", "pick system widget"),
        if (selectedAppWidgetId >= 0) L10n.t("привязан (id #$selectedAppWidgetId)", "bound (id #$selectedAppWidgetId)") else L10n.t("любой виджет из приложений Android", "any Android app widget")
    ) { subTv ->
        onPickSystemWidget?.invoke { newId, label ->
            if (selectedAppWidgetId >= 0 && selectedAppWidgetId != newId && selectedAppWidgetId != initialAppWidgetId) {
                onDeleteSystemWidget?.invoke(selectedAppWidgetId)
            }
            selectedAppWidgetId = newId
            subTv?.text = "$label (#$newId)"
            if (titleInput.text.isNullOrBlank()) titleInput.setText(label)
            refreshPreview()
        }
    }
    sysWidgetSection.addView(sheet.metroSectionLabel(L10n.t("системный виджет Android", "Android system widget"), palette, appearance))
    sysWidgetSection.addView(sysWidgetRow)

    val appGridSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val appGridRow = sheet.metroRow(
        palette,
        appearance,
        L10n.t("выбрать приложения для виджета", "pick apps for widget"),
        if (selectedAppGridPkgs.isEmpty()) L10n.t("по умолчанию: закреплённые", "default: pinned apps") else L10n.t("выбрано: ${selectedAppGridPkgs.size}", "selected: ${selectedAppGridPkgs.size}")
    ) { subTv ->
        closeInlineTapPicker()
        val workingList = selectedAppGridPkgs.toMutableList()
        showAppMultiPickerSheet(
            store = store,
            title = L10n.t("приложения виджета", "widget apps"),
            allApps = installedApps,
            selectedKeys = workingList
        ) {
            selectedAppGridPkgs.clear()
            selectedAppGridPkgs.addAll(workingList)
            subTv?.text = if (selectedAppGridPkgs.isEmpty()) L10n.t("по умолчанию: закреплённые", "default: pinned apps") else L10n.t("выбрано: ${selectedAppGridPkgs.size}", "selected: ${selectedAppGridPkgs.size}")
            refreshPreview()
        }
    }
    appGridSection.addView(sheet.metroSectionLabel(L10n.t("иконка папки", "folder icon", "icono de carpeta", "ordner-symbol", "icône du dossier", "文件夹图标"), palette, appearance))
    appGridSection.addView(buildFolderIconPicker(selectedFolderIcon, palette, appearance) { nextIcon ->
        selectedFolderIcon = nextIcon
        refreshPreview()
    })
    appGridSection.addView(sheet.metroSectionLabel(L10n.t("список приложений", "apps list", "lista de apps", "app-liste", "liste d'apps", "应用列表"), palette, appearance))
    appGridSection.addView(appGridRow)
    val gridColOpts = listOf(1, 2, 3)
    appGridSection.addView(sheet.metroSectionLabel(L10n.t("колонки в папке", "folder columns"), palette, appearance))
    appGridSection.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            listOf(L10n.t("1 кол.", "1 col"), L10n.t("2 кол.", "2 col"), L10n.t("3 кол.", "3 col")),
            gridColOpts.indexOf(selectedFolderCols).coerceAtLeast(0)
        ) { idx ->
            selectedFolderCols = gridColOpts[idx]
            refreshPreview()
        }
    )
    val previewModes = FolderPreviewMode.entries
    appGridSection.addView(sheet.metroSectionLabel(L10n.t("вид карточки папки", "folder card mode"), palette, appearance))
    appGridSection.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            previewModes.map { it.label },
            previewModes.indexOf(selectedFolderPreview).coerceAtLeast(0)
        ) { idx ->
            selectedFolderPreview = previewModes[idx]
            refreshPreview()
        }
    )
    appGridSection.addView(
        sheet.metroToggleRow(palette, appearance, L10n.t("разворачивать по тапу", "expand on tap"), selectedFolderExpandable) { on ->
            selectedFolderExpandable = on
            refreshPreview()
        }
    )

    // Battery fill side selector (LEFT / RIGHT / TOP / BOTTOM)
    val batterySection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val batterySides = BatteryFillSide.entries
    batterySection.addView(sheet.metroSectionLabel(L10n.t("сторона шкалы батареи", "battery fill side"), palette, appearance))
    batterySection.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            batterySides.map { it.label },
            batterySides.indexOf(selectedBatterySide).coerceAtLeast(0)
        ) { idx ->
            selectedBatterySide = batterySides[idx]
            refreshPreview()
        }
    )

    // Weather city search & optional coarse geolocation (Open-Meteo)
    val weatherSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    weatherSection.addView(sheet.metroSectionLabel(L10n.t("погода (Open-Meteo)", "weather (Open-Meteo)"), palette, appearance))
    val weatherCityInput = sheet.metroInput(L10n.t("введи город (например: Москва)", "enter city (e.g. London)"), selectedWeatherCity, palette, appearance)
    val weatherSearchResults = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val weatherSearchBtn = sheet.metroButton(L10n.t("найти город", "find city"), palette, appearance, primary = false) {
        val q = weatherCityInput.text.toString().trim()
        val repo = weatherRepo
        if (q.length < 2 || repo == null) {
            MetroNotice.show(L10n.t("введи минимум 2 буквы города", "enter at least 2 characters"))
            return@metroButton
        }
        weatherSearchResults.removeAllViews()
        weatherSearchResults.addView(TextView(context).apply {
            text = L10n.t("ищу город...", "searching city...")
            Ds.applyBody(this, appearance, palette.sheetInkMuted, 13f)
            setPadding(0, dp(4), 0, dp(6))
        })
        scope.launch(Dispatchers.Main) {
            repo.searchCities(q).onSuccess { cities ->
                weatherSearchResults.removeAllViews()
                if (cities.isEmpty()) {
                    weatherSearchResults.addView(TextView(context).apply {
                        text = L10n.t("ничего не найдено", "nothing found")
                        Ds.applyBody(this, appearance, palette.sheetInkMuted, 13f)
                    })
                } else {
                    cities.forEach { city ->
                        weatherSearchResults.addView(sheet.metroRow(palette, appearance, city.name, city.displayName) {
                            selectedWeatherCity = city.name
                            selectedWeatherLat = city.lat
                            selectedWeatherLon = city.lon
                            weatherCityInput.setText(city.name)
                            weatherSearchResults.removeAllViews()
                            Haptics.confirm(weatherSection)
                            refreshPreview()
                        })
                    }
                }
            }.onFailure {
                weatherSearchResults.removeAllViews()
                MetroNotice.show(L10n.aiNoNetwork)
            }
        }
    }
    weatherSection.addView(weatherCityInput)
    weatherSection.addView(weatherSearchBtn.apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(Ds.TOUCH_MIN_DP)
        ).apply { bottomMargin = dp(8) }
    })
    weatherSection.addView(weatherSearchResults)
    var setGeoToggleVisual: ((Boolean) -> Unit)? = null
    weatherSection.addView(
        sheet.metroToggleRow(
            palette,
            appearance,
            L10n.t("определять по геолокации", "use device location"),
            selectedWeatherUseLoc,
            onControllerReady = { setGeoToggleVisual = it }
        ) { on ->
            if (on && onRequestLocation != null) {
                onRequestLocation { granted ->
                    selectedWeatherUseLoc = granted
                    if (!granted) {
                        setGeoToggleVisual?.invoke(false)
                        MetroNotice.show(L10n.t("нет доступа к геолокации", "location access denied"))
                    }
                    refreshPreview()
                }
            } else {
                selectedWeatherUseLoc = on
                refreshPreview()
            }
        }
    )

    val codeSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val aiPromptInput = sheet.metroInput(L10n.t("опиши новый виджет с нуля (в стиле Apertura)", "describe a new widget from scratch (Apertura style)"), "", palette, appearance)
    val refineInput = sheet.metroInput(L10n.t("изменить текущий виджет (например: убери текст / увеличь кнопку)", "refine current widget (e.g. remove text / enlarge button)"), "", palette, appearance)

    val genAiBtn = sheet.metroButton(L10n.generateFromScratch, palette, appearance, primary = false) {}
    val refineAiBtn = sheet.metroButton(L10n.refineWithAi, palette, appearance, primary = false) {}

    val aiStatusBanner = TextView(context).apply {
        Ds.applyBody(this, appearance, palette.accent, 13.5f)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (palette.isLightBackdrop) 0x14000000 else 0x16FFFFFF)
            setStroke(1, palette.accent)
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }
        visibility = View.GONE
    }
    fun showAiStatus(msg: String, isError: Boolean = false) {
        aiStatusBanner.text = msg
        aiStatusBanner.setTextColor(if (isError) 0xFFD92B2B.toInt() else palette.accent)
        (aiStatusBanner.background as? GradientDrawable)?.setStroke(1, if (isError) 0xFFD92B2B.toInt() else palette.accent)
        aiStatusBanner.visibility = View.VISIBLE
    }

    val showRefineInitially = existing != null && existing.kind == WidgetKind.HTML_CUSTOM
    refineInput.visibility = if (showRefineInitially) View.VISIBLE else View.GONE
    refineAiBtn.visibility = if (showRefineInitially) View.VISIBLE else View.GONE

    genAiBtn.setOnClickListener {
        val prompt = aiPromptInput.text.toString().trim()
        if (prompt.isEmpty()) {
            MetroNotice.show(L10n.t("опиши идею виджета", "describe your widget idea"))
            return@setOnClickListener
        }
        Haptics.tick(it)
        aiPromptInput.setText("")
        genAiBtn.text = L10n.aiWorking
        genAiBtn.isEnabled = false
        showAiStatus(L10n.aiWorking)
        activeAiJob?.cancel()
        activeAiJob = scope.launch(Dispatchers.Main) {
            val res = aiClient.generateWidgetHtml(
                store.getAiConfig(),
                prompt,
                selectedPlacement,
                appearance,
                installedApps = installedApps
            )
            if (studioClosed) return@launch
            genAiBtn.text = L10n.generateFromScratch
            genAiBtn.isEnabled = true
            res.onSuccess { html ->
                codeInput.setText(html)
                if (titleInput.text.isNullOrBlank()) titleInput.setText(prompt.take(24))
                refineInput.visibility = View.VISIBLE
                refineAiBtn.visibility = View.VISIBLE
                Haptics.confirm(studioRoot)
                showAiStatus(L10n.aiWidgetReady)
                MetroNotice.show(L10n.aiWidgetReady)
                refreshPreview()
            }.onFailure { err ->
                val msg = err.message ?: L10n.aiNoNetwork
                showAiStatus(msg, isError = true)
                MetroNotice.show(msg, longDuration = true)
            }
        }
    }

    refineAiBtn.setOnClickListener {
        val tweak = refineInput.text.toString().trim()
        if (tweak.isEmpty()) return@setOnClickListener
        Haptics.tick(it)
        refineInput.setText("")
        refineAiBtn.text = L10n.aiRefining
        refineAiBtn.isEnabled = false
        showAiStatus(L10n.aiRefining)
        activeAiJob?.cancel()
        activeAiJob = scope.launch(Dispatchers.Main) {
            val res = aiClient.refineWidgetHtml(
                store.getAiConfig(),
                codeInput.text.toString(),
                tweak,
                selectedPlacement,
                appearance,
                installedApps = installedApps
            )
            if (studioClosed) return@launch
            refineAiBtn.text = L10n.refineWithAi
            refineAiBtn.isEnabled = true
            res.onSuccess { html ->
                codeInput.setText(html)
                Haptics.confirm(studioRoot)
                showAiStatus(L10n.aiWidgetRefined)
                MetroNotice.show(L10n.aiWidgetRefined)
                refreshPreview()
            }.onFailure { err ->
                val msg = err.message ?: L10n.aiNoNetwork
                showAiStatus(msg, isError = true)
                MetroNotice.show(msg, longDuration = true)
            }
        }
    }

    codeSection.addView(
        sheet.metroButton(L10n.customWidgetInfoBtn, palette, appearance, primary = false) {
            val infoBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            infoBox.addView(TextView(context).apply {
                text = L10n.customWidgetInfoBody
                Ds.applyBody(this, appearance, palette.sheetInk, 14f)
                setLineSpacing(dp(3).toFloat(), 1f)
            })
            sheet.presentPanel(
                kicker = L10n.help.uppercase(),
                title = L10n.customWidgetInfoTitle,
                palette = palette,
                appearance = appearance,
                content = infoBox,
                push = true
            )
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(Ds.TOUCH_MIN_DP)
            ).apply { topMargin = dp(8); bottomMargin = dp(6) }
        }
    )
    codeSection.addView(sheet.metroSectionLabel(L10n.t("шаблоны", "templates"), palette, appearance))
    val matchedTplIdx = WidgetTemplates.ALL.indexOfFirst { it.second.trim() == codeInput.text.toString().trim() }
    codeSection.addView(
        sheet.metroOptionStrip(palette, appearance, WidgetTemplates.ALL.map { it.first.lowercase() }, matchedTplIdx) { idx ->
            val (tplName, tplHtml) = WidgetTemplates.ALL[idx]
            codeInput.setText(tplHtml)
            if (titleInput.text.isNullOrBlank()) titleInput.setText(tplName)
            refineInput.visibility = View.VISIBLE
            refineAiBtn.visibility = View.VISIBLE
            refreshPreview()
        }
    )
    codeSection.addView(sheet.metroSectionLabel(L10n.t("генерация и доработка AI", "AI generation & editing"), palette, appearance))
    codeSection.addView(refineInput)
    codeSection.addView(refineAiBtn.apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(Ds.TOUCH_MIN_DP)
        ).apply { bottomMargin = dp(10) }
    })
    codeSection.addView(aiPromptInput)
    codeSection.addView(genAiBtn.apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(Ds.TOUCH_MIN_DP)
        ).apply { bottomMargin = dp(10) }
    })
    codeSection.addView(sheet.metroSectionLabel(L10n.t("код (html/css/js)", "code (html/css/js)"), palette, appearance))

    val htmlFileRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }
    }
    htmlFileRow.addView(
        sheet.metroButton(L10n.t("импорт .html", "import .html"), palette, appearance, primary = false) {
            onPickTextFile { uri ->
                scope.launch(Dispatchers.Main) {
                    val text = withContext(Dispatchers.IO) { store.readTextFromUri(uri) }
                    if (text != null && text.isNotBlank()) {
                        codeInput.setText(text)
                        if (titleInput.text.isNullOrBlank()) titleInput.setText("HTML-виджет")
                        refineInput.visibility = View.VISIBLE
                        refineAiBtn.visibility = View.VISIBLE
                        refreshPreview()
                        MetroNotice.show(L10n.t("файл загружен", "file loaded"))
                    } else {
                        MetroNotice.show(L10n.t("не удалось прочитать .html", "failed to read .html"))
                    }
                }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f).apply { marginEnd = dp(10) }
        }
    )
    htmlFileRow.addView(
        sheet.metroButton(L10n.t("экспорт .html", "export .html"), palette, appearance, primary = false) {
            val safeName = titleInput.text.toString().trim()
                .replace(Regex("[^a-zA-Z0-9а-яА-Я_-]+"), "_")
                .ifBlank { "widget" } + ".html"
            onExportHtml(safeName, codeInput.text.toString())
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f)
        }
    )
    codeSection.addView(htmlFileRow)
    codeSection.addView(codeInput)

    val nativeAiSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val nativeAiInput = sheet.metroInput(L10n.t("изменить этот виджет через AI (переведёт в HTML)", "edit this widget with AI (converts to HTML)"), "", palette, appearance)
    val nativeAiBtn = sheet.metroButton(L10n.refineWithAi, palette, appearance, primary = false) {}
    nativeAiSection.addView(sheet.metroSectionLabel(L10n.t("доработка через AI", "refine with AI"), palette, appearance))
    nativeAiSection.addView(nativeAiInput)
    nativeAiSection.addView(nativeAiBtn.apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(Ds.TOUCH_MIN_DP)
        ).apply { bottomMargin = dp(10) }
    })

    fun syncKindVisibility() {
        val showBody = selectedKind == WidgetKind.NOTE || selectedKind == WidgetKind.TIMER || selectedKind == WidgetKind.CHECKLIST
        val showLayout = selectedKind in setOf(
            WidgetKind.CLOCK, WidgetKind.BATTERY, WidgetKind.NOTE, WidgetKind.TIMER, WidgetKind.MEDIA,
            WidgetKind.APP_GRID, WidgetKind.WEATHER, WidgetKind.GOOGLE_SEARCH,
            WidgetKind.CALENDAR_GRID, WidgetKind.SCREEN_TIME, WidgetKind.CHECKLIST,
            WidgetKind.MUSIC_HUB, WidgetKind.GALLERY, WidgetKind.CALENDAR, WidgetKind.NOTES_HUB
        )
        layoutSection.visibility = if (showLayout) View.VISIBLE else View.GONE
        tapActionSection.visibility = if (selectedKind == WidgetKind.SYSTEM_WIDGET || selectedKind == WidgetKind.APP_GRID) View.GONE else View.VISIBLE
        nativeAiSection.visibility = if (selectedKind == WidgetKind.HTML_CUSTOM || selectedKind == WidgetKind.SYSTEM_WIDGET) View.GONE else View.VISIBLE
        mediaSection.visibility = if (selectedKind == WidgetKind.MEDIA) View.VISIBLE else View.GONE
        batterySection.visibility = if (selectedKind == WidgetKind.BATTERY) View.VISIBLE else View.GONE
        weatherSection.visibility = if (selectedKind == WidgetKind.WEATHER) View.VISIBLE else View.GONE
        bodySection.visibility = if (showBody) View.VISIBLE else View.GONE
        bodyLabel.text = when (selectedKind) {
            WidgetKind.TIMER -> L10n.t("МИНУТЫ", "MINUTES")
            WidgetKind.CHECKLIST -> L10n.t("ЗАДАЧИ (ПО СТРОКЕ)", "TASKS (ONE PER LINE)")
            else -> L10n.t("ТЕКСТ ЗАМЕТКИ", "NOTE TEXT")
        }
        photoSection.visibility = if (selectedKind == WidgetKind.PHOTO) View.VISIBLE else View.GONE
        sysWidgetSection.visibility = if (selectedKind == WidgetKind.SYSTEM_WIDGET) View.VISIBLE else View.GONE
        appGridSection.visibility = if (selectedKind == WidgetKind.APP_GRID) View.VISIBLE else View.GONE
        codeSection.visibility = if (selectedKind == WidgetKind.HTML_CUSTOM) View.VISIBLE else View.GONE
        refreshPreview()
    }

    val kinds = WidgetKind.entries
    var selectKindStrip: ((Int) -> Unit)? = null
    val kindSeg = sheet.metroOptionStrip(
        palette,
        appearance,
        kinds.map { L10n.kindLabel(it) },
        kinds.indexOf(selectedKind),
        onControllerReady = { selectKindStrip = it }
    ) { idx ->
        selectedKind = kinds[idx]
        syncKindVisibility()
    }

    nativeAiBtn.setOnClickListener {
        val tweak = nativeAiInput.text.toString().trim()
        if (tweak.isEmpty()) {
            MetroNotice.show(L10n.t("опиши что изменить через AI", "describe what to change with AI"))
            return@setOnClickListener
        }
        Haptics.tick(it)
        nativeAiInput.setText("")
        nativeAiBtn.text = L10n.t("генерирую...", "generating...")
        nativeAiBtn.isEnabled = false
        val baseContext = "Исходный виджет: тип ${selectedKind.label}, название «${titleInput.text.toString().trim().ifBlank { selectedKind.label }}»" +
            bodyInput.text.toString().trim().takeIf { b -> b.isNotBlank() }?.let { b -> ", текст/значение: $b" }.orEmpty() +
            ". Пожелание пользователя: $tweak"
        activeAiJob?.cancel()
        activeAiJob = scope.launch(Dispatchers.Main) {
            val res = aiClient.generateWidgetHtml(
                store.getAiConfig(),
                baseContext,
                selectedPlacement,
                appearance,
                installedApps = installedApps
            )
            if (studioClosed) return@launch
            nativeAiBtn.text = L10n.refineWithAi
            nativeAiBtn.isEnabled = true
            res.onSuccess { html ->
                selectedKind = WidgetKind.HTML_CUSTOM
                selectKindStrip?.invoke(kinds.indexOf(WidgetKind.HTML_CUSTOM))
                codeInput.setText(html)
                refineInput.visibility = View.VISIBLE
                refineAiBtn.visibility = View.VISIBLE
                Haptics.confirm(studioRoot)
                showAiStatus(L10n.aiWidgetReady)
                MetroNotice.show(L10n.aiWidgetReady)
                syncKindVisibility()
            }.onFailure { err ->
                val msg = err.message ?: L10n.aiNoNetwork
                showAiStatus(msg, isError = true)
                MetroNotice.show(msg, longDuration = true)
            }
        }
    }

    box.addView(sheet.metroSectionLabel(L10n.t("превью", "preview"), palette, appearance))
    box.addView(previewFrame)
    box.addView(aiStatusBanner)
    box.addView(sheet.metroSectionLabel(L10n.t("название", "title"), palette, appearance))
    box.addView(titleInput)
    box.addView(sheet.metroSectionLabel(L10n.t("размещение", "placement"), palette, appearance))
    box.addView(placementSeg)
    box.addView(spanSection)
    box.addView(sheet.metroSectionLabel(L10n.t("тип", "type"), palette, appearance))
    box.addView(kindSeg)
    box.addView(layoutSection)
    box.addView(tapActionSection)
    box.addView(mediaSection)
    box.addView(batterySection)
    box.addView(weatherSection)
    box.addView(bodySection)
    box.addView(photoSection)
    box.addView(sysWidgetSection)
    box.addView(appGridSection)
    box.addView(nativeAiSection)
    box.addView(codeSection)

    syncKindVisibility()

    fun cleanupStudio(discardUnsaved: Boolean = false) {
        studioClosed = true
        activeAiJob?.cancel()
        previewDebounceJob?.cancel()
        renderer.destroyWebViews(previewFrame)
        if (discardUnsaved && !studioCommitted) {
            if (selectedAppWidgetId >= 0 && selectedAppWidgetId != initialAppWidgetId) {
                onDeleteSystemWidget?.invoke(selectedAppWidgetId)
                selectedAppWidgetId = -1
            }
            if (selectedImagePath.isNotBlank() && selectedImagePath != initialImagePath) {
                runCatching { File(selectedImagePath).delete() }
                selectedImagePath = ""
            }
        }
    }
    previewFrame.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {}
        override fun onViewDetachedFromWindow(v: View) { cleanupStudio(discardUnsaved = !studioCommitted) }
    })

    var armedDelete = false
    val actions = buildList<Pair<String, () -> Unit>> {
        if (existing != null) {
            add(L10n.delete to {
                if (!armedDelete) {
                    armedDelete = true
                    MetroNotice.show(L10n.pressAgainConfirm)
                    scroll.postDelayed({ armedDelete = false }, 3000L)
                } else {
                    studioCommitted = true
                    cleanupStudio()
                    if (existing.appWidgetId >= 0) {
                        onDeleteSystemWidget?.invoke(existing.appWidgetId)
                    }
                    if (selectedAppWidgetId >= 0 && selectedAppWidgetId != existing.appWidgetId) {
                        onDeleteSystemWidget?.invoke(selectedAppWidgetId)
                    }
                    if (selectedImagePath.isNotBlank() && selectedImagePath != initialImagePath) {
                        runCatching { File(selectedImagePath).delete() }
                    }
                    store.deleteWidget(existing.id)
                    onSaved()
                    sheet.popOrDismiss()
                }
                Unit
            })
            add(L10n.duplicate to {
                studioCommitted = true
                val draft = buildDraftItem()
                cleanupStudio()
                scope.launch(Dispatchers.Main) {
                    val copiedImage = if (draft.kind == WidgetKind.PHOTO && draft.imagePath.isNotBlank()) {
                        withContext(Dispatchers.IO) { store.duplicateImageFile(draft.imagePath, "widget") } ?: ""
                    } else ""
                    val copy = draft.copy(
                        id = java.util.UUID.randomUUID().toString().take(8),
                        title = "${draft.title} (${L10n.copySuffix})",
                        appWidgetId = if (draft.kind == WidgetKind.SYSTEM_WIDGET) -1 else draft.appWidgetId,
                        imagePath = copiedImage
                    )
                    store.upsertWidget(copy)
                    onSaved()
                    sheet.popOrDismiss()
                }
            })
        }
        fun resolveSmartHomePlacement(candidate: WidgetItem, isExistingEdit: Boolean): WidgetItem {
            if (candidate.placement != WidgetPlacement.MINI) return candidate
            val curApp = store.getAppearance()
            val otherMinis = store.getWidgets().filter { it.placement == WidgetPlacement.MINI && it.id != candidate.id }
            val usedUnits = otherMinis.sumOf { it.slotUnits }
            val neededUnits = usedUnits + candidate.slotUnits
            val maxUnits = (curApp.miniWidgetLimit.coerceIn(2, 6) * 4).coerceAtLeast(4)
            if (otherMinis.isEmpty() || neededUnits <= maxUnits) return candidate
            // Try gently raising miniWidgetLimit up to 6 so existing layout stays intact
            val neededLimit = ((neededUnits + 3) / 4).coerceAtMost(6)
            if (neededUnits <= neededLimit * 4 && neededLimit > curApp.miniWidgetLimit) {
                store.saveAppearance(curApp.copy(miniWidgetLimit = neededLimit))
                return candidate
            }
            // Home is genuinely full -> move newly created MINI widget to BOARD instead of silently hiding it!
            if (!isExistingEdit) {
                MetroNotice.show(L10n.t("на главном нет места — добавлено на доску виджетов", "home is full — placed on widget board"))
                return candidate.copy(placement = WidgetPlacement.BOARD)
            }
            return candidate
        }

        add(L10n.save to {
            studioCommitted = true
            val rawItem = buildDraftItem()
            val item = resolveSmartHomePlacement(rawItem, isExistingEdit = existing != null)
            cleanupStudio()
            if (initialAppWidgetId >= 0 && (item.kind != WidgetKind.SYSTEM_WIDGET || item.appWidgetId != initialAppWidgetId)) {
                onDeleteSystemWidget?.invoke(initialAppWidgetId)
            }
            if (item.kind != WidgetKind.PHOTO && selectedImagePath.isNotBlank() && selectedImagePath != initialImagePath) {
                runCatching { File(selectedImagePath).delete() }
            }
            store.upsertWidget(item)
            onSaved()
            sheet.popOrDismiss()
        })
    }

    sheet.presentFull(
        kicker = L10n.studioKicker,
        palette = palette,
        appearance = appearance,
        headerView = sheet.metroHeader(if (existing == null) L10n.studioNew else L10n.studioEdit, palette, appearance),
        bodyView = studioRoot,
        footerActions = actions,
        push = push,
        onCancel = { cleanupStudio(discardUnsaved = true) }
    )
}

