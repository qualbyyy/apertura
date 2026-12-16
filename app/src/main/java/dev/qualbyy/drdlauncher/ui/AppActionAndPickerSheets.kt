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


internal fun OverlaySheetHost.showModelPickerSheet(
    store: LauncherStore,
    models: List<String>,
    currentModel: String,
    onSelected: (String) -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(Ds.SPACE_LG), dp(4), dp(Ds.SPACE_LG), dp(16))
    }
    val searchInput = sheet.metroInput(L10n.t("поиск модели (${models.size})...", "search model (${models.size})..."), "", palette, appearance)
    root.addView(searchInput)

    val listScroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
    }
    val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    listScroll.addView(listCol)
    root.addView(listScroll)

    fun renderList(query: String) {
        listCol.removeAllViews()
        val q = query.trim().lowercase(Locale.getDefault())
        val filtered = if (q.isEmpty()) models else models.filter { it.lowercase(Locale.getDefault()).contains(q) }
        filtered.take(120).forEach { modelId ->
            val sub = if (modelId.equals(currentModel.trim(), ignoreCase = true)) L10n.t("выбрана сейчас", "currently active") else null
            listCol.addView(sheet.metroRow(palette, appearance, modelId, sub) {
                sheet.popOrDismiss()
                onSelected(modelId)
            })
        }
    }
    renderList("")
    searchInput.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            val q = s?.toString() ?: ""
            searchInput.post { renderList(q) }
        }
        override fun afterTextChanged(s: Editable?) {}
    })

    sheet.presentFull(
        kicker = L10n.t("МОДЕЛИ AI", "AI MODELS"),
        palette = palette,
        appearance = appearance,
        headerView = sheet.metroHeader(L10n.t("выбор модели", "select model"), palette, appearance),
        bodyView = root,
        push = true
    )
}


internal fun OverlaySheetHost.presentSystemWidgetPickerSheet(
    store: LauncherStore,
    providers: List<Pair<String, AppWidgetProviderInfo>>,
    onProviderChosen: (AppWidgetProviderInfo, String) -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(Ds.SPACE_LG), dp(4), dp(Ds.SPACE_LG), dp(16))
    }
    val searchInput = sheet.metroInput(L10n.t("поиск виджета (${providers.size})...", "search widget (${providers.size})..."), "", palette, appearance)
    root.addView(searchInput)

    val listScroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
    }
    val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    listScroll.addView(listCol)
    root.addView(listScroll)

    fun renderList(query: String) {
        listCol.removeAllViews()
        val q = query.trim().lowercase(Locale.getDefault())
        val filtered = if (q.isEmpty()) providers else providers.filter { (appAndLabel, info) ->
            appAndLabel.lowercase(Locale.getDefault()).contains(q) ||
                info.provider.packageName.lowercase(Locale.getDefault()).contains(q)
        }
        filtered.take(100).forEach { (displayTitle, info) ->
            val widgetName = runCatching { info.loadLabel(context.packageManager) }.getOrNull().orEmpty()
            listCol.addView(sheet.metroRow(palette, appearance, displayTitle, "${info.minWidth}×${info.minHeight} dp") {
                sheet.popOrDismiss()
                onProviderChosen(info, widgetName.ifBlank { displayTitle })
            })
        }
    }
    renderList("")
    searchInput.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            val q = s?.toString() ?: ""
            searchInput.post { renderList(q) }
        }
        override fun afterTextChanged(s: Editable?) {}
    })

    sheet.presentFull(
        kicker = L10n.t("ВИДЖЕТЫ ANDROID", "ANDROID WIDGETS"),
        palette = palette,
        appearance = appearance,
        headerView = sheet.metroHeader(L10n.t("выбор виджета", "pick widget"), palette, appearance),
        bodyView = root,
        push = true
    )
}


internal fun OverlaySheetHost.showHiddenAppsSheet(
    store: LauncherStore,
    allApps: List<AppEntry>,
    onChanged: () -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val hiddenSet = store.getHiddenPackages()
    val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    hiddenSet.forEach { key ->
        val label = allApps.firstOrNull { it.key == key || it.packageName == key }?.label ?: key
        box.addView(sheet.metroRow(palette, appearance, label, L10n.t("вернуть в список", "restore to list")) {
            store.toggleHidden(key)
            onChanged()
            sheet.popOrDismiss()
        })
    }

    sheet.presentPanel(
        kicker = L10n.t("СИСТЕМА", "SYSTEM"),
        title = L10n.t("скрытые приложения", "hidden apps"),
        palette = palette,
        appearance = appearance,
        content = box,
        footerActions = listOf(L10n.t("показать все", "unhide all") to {
            store.unhideAll()
            onChanged()
            sheet.popOrDismiss()
        }),
        push = true
    )
}


internal fun OverlaySheetHost.showAppsReorderSheet(
    store: LauncherStore,
    title: String,
    apps: List<AppEntry>,
    originalKeys: List<String>,
    onReordered: (List<String>) -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val wrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    wrap.addView(
        sheet.metroDraggableList(
            palette = palette,
            items = apps,
            buildContent = { app ->
                TextView(context).apply {
                    text = if (app.isWorkProfile) Ds.withWorkBadge(context, app.label, palette.sheetInk) else app.label
                    Ds.applySettingTitle(this, appearance, palette.sheetInk)
                    setPadding(0, dp(10), 0, dp(10))
                }
            },
            onReordered = { reordered ->
                val keys = reordered.map { app ->
                    if (app.key in originalKeys) app.key else app.packageName
                }
                onReordered(keys)
            }
        )
    )
    sheet.presentPanel(
        kicker = L10n.t("ПОРЯДОК", "REORDER", "ORDENAR", "SORTIEREN", "TRIER", "排序"),
        title = title,
        palette = palette,
        appearance = appearance,
        content = wrap,
        footerActions = listOf(L10n.done to { sheet.popOrDismiss() }),
        push = true
    )
}


internal fun OverlaySheetHost.presentQuickNoteSheet(
    store: LauncherStore,
    item: WidgetItem,
    onSaved: () -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val input = sheet.metroInput(L10n.t("текст заметки...", "note text..."), item.body, palette, appearance, multiline = true)
    box.addView(input)

    sheet.presentPanel(
        kicker = L10n.t("ЗАМЕТКА", "NOTE"),
        title = item.title.lowercase(Locale("ru")),
        palette = palette,
        appearance = appearance,
        content = box,
        footerActions = listOf(
            L10n.save to {
                store.upsertWidget(item.copy(body = input.text.toString().trim()))
                dismiss()
                onSaved()
            }
        )
    )
}


internal fun OverlaySheetHost.presentAppActionSheet(
    store: LauncherStore,
    app: AppEntry,
    isPinned: Boolean,
    currentAlias: String,
    shortcuts: List<AppShortcutItem> = emptyList(),
    canUninstall: Boolean = false,
    onLaunchShortcut: ((AppShortcutItem) -> Unit)? = null,
    onPickCustomIcon: (((String) -> Unit) -> Unit)? = null,
    onUninstall: (() -> Unit)? = null,
    onStartDragReorder: (() -> Unit)? = null,
    onAppDetails: () -> Unit,
    onChanged: () -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    if (shortcuts.isNotEmpty() && onLaunchShortcut != null) {
        box.addView(sheet.metroSectionLabel(L10n.quickActions, palette, appearance))
        shortcuts.forEach { sc ->
            box.addView(sheet.metroRow(palette, appearance, sc.label) {
                dismiss()
                onLaunchShortcut(sc)
            })
        }
        box.addView(sheet.hairline(palette))
    }

    val aliasInput = sheet.metroInput(L10n.renameHint, currentAlias, palette, appearance)
    box.addView(sheet.metroSectionLabel(L10n.rename, palette, appearance))
    box.addView(aliasInput)

    // Per-app icon mode & custom image import
    val currentOverride = store.getAppIconOverrides()[app.key]
        ?: store.getAppIconOverrides()[app.packageName]
        ?: AppIconOverride()
    var draftOverride = currentOverride
    val overrideModes = AppIconOverrideMode.entries
    box.addView(sheet.metroSectionLabel(L10n.appIcon, palette, appearance))
    box.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            overrideModes.map { it.label },
            overrideModes.indexOf(draftOverride.mode).coerceAtLeast(0)
        ) { idx ->
            val chosen = overrideModes[idx]
            if (chosen == AppIconOverrideMode.CUSTOM && onPickCustomIcon != null) {
                onPickCustomIcon { savedPath ->
                    draftOverride = AppIconOverride(AppIconOverrideMode.CUSTOM, savedPath)
                    store.setAppIconOverride(app.key, draftOverride)
                    onChanged()
                    MetroNotice.show(L10n.t("иконка обновлена", "icon updated"))
                }
            } else {
                draftOverride = draftOverride.copy(mode = chosen)
                store.setAppIconOverride(app.key, draftOverride)
                onChanged()
            }
        }
    )

    val pinnedList = store.getPinnedPackages()
    val pinKey = if (app.key in pinnedList) app.key else app.packageName
    val pinnedIdx = if (isPinned) pinnedList.indexOf(pinKey) else -1
    if (pinnedIdx >= 0 && pinnedList.size > 1 && onStartDragReorder != null) {
        box.addView(sheet.metroRow(
            palette,
            appearance,
            L10n.t("переместить на главном", "reorder on home", "ordenar en inicio", "auf start sortieren", "réorganiser sur l'accueil", "在主页排序"),
            L10n.t("перетащить пальцем в списке", "drag to reorder pinned apps", "arrastra para ordenar", "zum sortieren ziehen", "glisser pour trier", "拖动排序")
        ) {
            dismiss()
            onStartDragReorder()
        })
    }
    if (pinnedIdx > 0) {
        box.addView(sheet.metroRow(palette, appearance, L10n.moveUp) {
            store.movePinned(pinKey, -1)
            dismiss()
            onChanged()
        })
    }
    if (pinnedIdx >= 0 && pinnedIdx < pinnedList.lastIndex) {
        box.addView(sheet.metroRow(palette, appearance, L10n.moveDown) {
            store.movePinned(pinKey, 1)
            dismiss()
            onChanged()
        })
    }
    box.addView(sheet.metroRow(
        palette,
        appearance,
        if (isPinned) L10n.unpinFromHome else L10n.pinToHome
    ) {
        store.togglePin(if (isPinned) pinKey else app.key)
        dismiss()
        onChanged()
    })
    box.addView(sheet.metroRow(palette, appearance, L10n.hideFromList) {
        store.toggleHidden(app.key)
        dismiss()
        onChanged()
    })
    if (app.shortcutId.isBlank()) {
        box.addView(sheet.metroRow(palette, appearance, L10n.appInfo) {
            dismiss()
            onAppDetails()
        })
    }
    if ((canUninstall || app.shortcutId.isNotBlank()) && onUninstall != null) {
        box.addView(sheet.hairline(palette))
        box.addView(sheet.metroRow(
            palette,
            appearance,
            if (app.shortcutId.isNotBlank()) L10n.removeShortcut else L10n.uninstallApp
        ) {
            dismiss()
            onUninstall()
        }.also { row ->
            (row.getChildAt(0) as? TextView)?.setTextColor(0xFFD92B2B.toInt())
        })
    }

    sheet.presentPanel(
        kicker = L10n.appKicker,
        title = currentAlias.ifBlank { app.label },
        palette = palette,
        appearance = appearance,
        content = box,
        footerActions = listOf(L10n.save to {
            store.setAppAlias(app.key, aliasInput.text.toString())
            dismiss()
            onChanged()
        })
    )
}


internal fun OverlaySheetHost.presentJsPromptSheet(
    store: LauncherStore,
    title: String,
    defaultValue: String,
    onResult: (String?) -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val input = sheet.metroInput(title, defaultValue, palette, appearance, multiline = true)
    box.addView(input)

    var delivered = false
    fun deliver(res: String?) {
        if (delivered) return
        delivered = true
        onResult(res)
    }

    sheet.presentPanel(
        kicker = L10n.t("ВИДЖЕТ", "WIDGET", "WIDGET", "WIDGET", "WIDGET", "小部件"),
        title = title,
        palette = palette,
        appearance = appearance,
        content = box,
        footerActions = listOf(
            L10n.cancel to {
                sheet.dismiss(triggerCancel = false)
                deliver(null)
            },
            L10n.done to {
                val value = input.text.toString()
                sheet.dismiss(triggerCancel = false)
                deliver(value)
            }
        ),
        onCancel = { deliver(null) }
    )
}


/** Visual 1x1..4x4 widget size selector with live proportional preview. */
internal fun OverlaySheetHost.presentWidgetSizePickerSheet(
    store: LauncherStore,
    renderer: WidgetRenderer,
    item: WidgetItem,
    onDismiss: () -> Unit = {},
    onApply: (cols: Int, rows: Int) -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    var selCols = item.effectiveCols.coerceIn(1, 4)
    var selRows = item.effectiveRows.coerceIn(1, 4)

    val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    // Proportional live preview stage (4x4 conceptual grid)
    val previewStage = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (palette.isLightBackdrop) 0x0A000000 else 0x10FFFFFF)
            setStroke(1, palette.sheetHairline)
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(176)
        ).apply { bottomMargin = dp(12) }
    }

    val sizeReadout = TextView(context).apply {
        Ds.applyMicro(this, appearance, palette.accent)
        textSize = 12f
        gravity = Gravity.CENTER
        setPadding(0, 0, 0, dp(8))
    }

    fun updatePreview() {
        sizeReadout.text = "$selCols × $selRows"
        renderer.destroyWebViews(previewStage)
        previewStage.removeAllViews()
        val stageW = previewStage.width.takeIf { it > 0 } ?: dp(280)
        val stageH = previewStage.height.takeIf { it > 0 } ?: dp(176)
        val pad = dp(10)
        val availW = (stageW - pad * 2).coerceAtLeast(dp(64))
        val availH = (stageH - pad * 2).coerceAtLeast(dp(48))
        val tileW = (availW * (selCols / 4f)).toInt().coerceAtLeast(dp(48))
        val tileH = (availH * (selRows / 4f)).toInt().coerceAtLeast(dp(36))

        val draft = item.copy(
            spanCols = selCols,
            spanRows = selRows,
            span = WidgetSpan.fromDimensions(selCols, selRows)
        )
        val previewFrame = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.TRANSPARENT)
                setStroke(dp(1).coerceAtLeast(2), palette.accent)
            }
            addView(
                renderer.buildView(draft, isPreview = true),
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        previewStage.addView(
            previewFrame,
            FrameLayout.LayoutParams(tileW, tileH, Gravity.CENTER)
        )
    }

    // Interactive 4x4 grid matrix
    val matrix = GridLayout(context).apply {
        columnCount = 4
        rowCount = 4
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(6) }
    }
    val cellViews = Array(4) { arrayOfNulls<TextView>(4) }

    fun styleMatrix() {
        for (r in 0 until 4) {
            for (c in 0 until 4) {
                val tv = cellViews[r][c] ?: continue
                val inside = (c + 1) <= selCols && (r + 1) <= selRows
                val isCorner = (c + 1) == selCols && (r + 1) == selRows
                tv.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(
                        when {
                            isCorner -> palette.accent
                            inside -> (0x55 shl 24) or (palette.accent and 0x00FFFFFF)
                            else -> if (palette.isLightBackdrop) 0x0C000000 else 0x10FFFFFF
                        }
                    )
                    setStroke(1, if (inside) palette.accent else palette.sheetHairline)
                }
                tv.setTextColor(
                    if (isCorner) Ds.contrastInkFor(palette.accent)
                    else if (inside) palette.sheetInk
                    else palette.sheetInkMuted
                )
            }
        }
    }

    val cellGap = dp(4)
    for (r in 0 until 4) {
        for (c in 0 until 4) {
            val tv = TextView(context).apply {
                text = "${c + 1}×${r + 1}"
                Ds.applyMicro(this, appearance, palette.sheetInkMuted)
                textSize = 11f
                gravity = Gravity.CENTER
                minimumHeight = dp(44)
                setOnClickListener {
                    Haptics.tick(it)
                    selCols = c + 1
                    selRows = r + 1
                    styleMatrix()
                    updatePreview()
                }
            }
            cellViews[r][c] = tv
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(r),
                GridLayout.spec(c, 1f)
            ).apply {
                width = 0
                height = dp(44)
                setMargins(cellGap / 2, cellGap / 2, cellGap / 2, cellGap / 2)
            }
            matrix.addView(tv, lp)
        }
    }

    content.addView(previewStage)
    content.addView(sizeReadout)
    content.addView(matrix)
    styleMatrix()
    previewStage.post { updatePreview() }

    sheet.presentPanel(
        kicker = L10n.t("РАЗМЕР ВИДЖЕТА", "WIDGET SIZE", "TAMAÑO DEL WIDGET", "WIDGET-GRÖSSE", "TAILLE DU WIDGET", "小部件尺寸"),
        title = item.title.ifBlank { L10n.kindLabel(item.kind) },
        palette = palette,
        appearance = appearance,
        content = content,
        footerActions = listOf(
            L10n.cancel to {
                renderer.destroyWebViews(previewStage)
                sheet.popOrDismiss()
                onDismiss()
            },
            L10n.t("применить", "apply", "aplicar", "anwenden", "appliquer", "应用") to {
                renderer.destroyWebViews(previewStage)
                sheet.popOrDismiss()
                onApply(selCols, selRows)
            }
        ),
        onCancel = {
            renderer.destroyWebViews(previewStage)
            onDismiss()
        }
    )
}
