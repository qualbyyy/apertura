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


internal fun OverlaySheetHost.presentFolderSheet(
    store: LauncherStore,
    folder: AppFolder,
    allApps: List<AppEntry>,
    iconManager: AppIconManager? = null,
    scope: CoroutineScope? = null,
    onLaunchApp: (AppEntry) -> Unit,
    onLongClickApp: ((AppEntry) -> Unit)? = null,
    onChanged: () -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    var currentFolder = folder
    val iconTint = if (appearance.appIconUseAccent) palette.accent else palette.sheetInk

    fun resolveApps(f: AppFolder): List<AppEntry> = f.packages.mapNotNull { key ->
        allApps.firstOrNull { it.key == key || it.packageName == key }
    }

    fun renderFolderBody() {
        val latest = store.getFolders().firstOrNull { it.id == folder.id }
        if (latest == null) {
            sheet.popOrDismiss()
            return
        }
        currentFolder = latest
        box.removeAllViews()
        val resolved = resolveApps(currentFolder)
        val cols = currentFolder.columns.coerceIn(1, 3)
        if (resolved.isEmpty()) {
            box.addView(TextView(context).apply {
                text = L10n.folderEmpty
                Ds.applyBody(this, appearance, palette.sheetInkMuted, 14f)
                setPadding(0, dp(8), 0, dp(8))
            })
        } else {
            addFolderAppGrid(box, resolved, cols, appearance, palette, iconManager, scope, iconTint, onLaunchApp, onLongClickApp)
        }
    }
    renderFolderBody()

    val footerList = buildList<Pair<String, () -> Unit>> {
        add(L10n.t("порядок", "reorder", "ordenar", "sortieren", "trier", "排序") to {
            val resolved = resolveApps(currentFolder)
            if (resolved.size <= 1) {
                MetroNotice.show(L10n.t("нужно минимум 2 приложения", "add at least 2 apps first"))
            } else {
                showAppsReorderSheet(
                    store = store,
                    title = currentFolder.name,
                    apps = resolved,
                    originalKeys = currentFolder.packages
                ) { reorderedKeys ->
                    currentFolder = currentFolder.copy(packages = reorderedKeys)
                    store.upsertFolder(currentFolder)
                    onChanged()
                }
            }
        })
        add(L10n.configure to {
            showFolderEditorSheet(store, currentFolder, allApps, push = true) {
                onChanged()
            }
        })
    }

    sheet.presentPanel(
        kicker = L10n.folderKicker,
        title = currentFolder.name,
        palette = palette,
        appearance = appearance,
        content = box,
        footerActions = footerList
    )
    sheet.setTopOnReveal { renderFolderBody() }
}


internal fun OverlaySheetHost.presentAppGridSheet(
    store: LauncherStore,
    item: WidgetItem,
    allApps: List<AppEntry>,
    iconManager: AppIconManager? = null,
    scope: CoroutineScope? = null,
    onLaunchApp: (AppEntry) -> Unit,
    onLongClickApp: ((AppEntry) -> Unit)? = null,
    onEditWidget: () -> Unit,
    onChanged: () -> Unit = {}
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    var currentItem = item
    val aliases = store.getAppAliases()
    val cached = store.getPinnedLabelCache()
    val shortcuts = store.getPinnedShortcuts()
    val pm = context.packageManager
    val iconTint = if (appearance.appIconUseAccent) palette.accent else palette.sheetInk

    fun resolveGridKeys(w: WidgetItem): List<String> =
        w.body.split(",").map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { store.getPinnedPackages() }

    fun resolveGridApps(keys: List<String>): List<AppEntry> = keys.map { rawKey ->
        allApps.firstOrNull { it.key == rawKey || it.packageName == rawKey } ?: run {
            if (rawKey.startsWith("shortcut:")) {
                val sc = shortcuts.firstOrNull { it.key == rawKey }
                AppEntry(
                    label = sc?.label ?: rawKey.substringAfterLast(':'),
                    packageName = sc?.packageName ?: "",
                    activityName = "",
                    userSerial = sc?.userSerial ?: 0L,
                    isWorkProfile = (sc?.userSerial ?: 0L) != 0L,
                    shortcutId = sc?.id ?: ""
                )
            } else {
                val (pkg, serial) = AppEntry.parseKey(rawKey)
                val label = aliases[rawKey]
                    ?: aliases[pkg]
                    ?: cached[rawKey]
                    ?: cached[pkg]
                    ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
                        .getOrDefault(pkg.substringAfterLast('.'))
                AppEntry(label, pkg, "", userSerial = serial, isWorkProfile = serial != 0L)
            }
        }
    }

    fun renderGridBody() {
        val latest = store.getWidgets().firstOrNull { it.id == item.id }
        if (latest == null) {
            sheet.popOrDismiss()
            return
        }
        currentItem = latest
        box.removeAllViews()
        val resolvedList = resolveGridApps(resolveGridKeys(currentItem))
        val cols = currentItem.folderColumns.coerceIn(1, 3)
        if (resolvedList.isEmpty()) {
            box.addView(TextView(context).apply {
                text = L10n.folderEmpty
                Ds.applyBody(this, appearance, palette.sheetInkMuted, 14f)
                setPadding(0, dp(8), 0, dp(8))
            })
        } else {
            addFolderAppGrid(box, resolvedList, cols, appearance, palette, iconManager, scope, iconTint, onLaunchApp, onLongClickApp)
        }
    }
    renderGridBody()

    val initialCount = resolveGridKeys(currentItem).size
    val gridFooters = buildList<Pair<String, () -> Unit>> {
        add(L10n.t("порядок", "reorder", "ordenar", "sortieren", "trier", "排序") to {
            val keys = resolveGridKeys(currentItem)
            val resolvedList = resolveGridApps(keys)
            if (resolvedList.size <= 1) {
                MetroNotice.show(L10n.t("нужно минимум 2 приложения", "add at least 2 apps first"))
            } else {
                showAppsReorderSheet(
                    store = store,
                    title = currentItem.title.ifBlank { L10n.folderDefault },
                    apps = resolvedList,
                    originalKeys = keys
                ) { reorderedKeys ->
                    currentItem = currentItem.copy(body = reorderedKeys.joinToString(","))
                    store.upsertWidget(currentItem)
                    onChanged()
                }
            }
        })
        add(L10n.configure to {
            onEditWidget()
        })
    }

    sheet.presentPanel(
        kicker = "${L10n.folderKicker} · $initialCount",
        title = currentItem.title.ifBlank { L10n.folderDefault },
        palette = palette,
        appearance = appearance,
        content = box,
        footerActions = gridFooters
    )
    sheet.setTopOnReveal { renderGridBody() }
}


internal fun OverlaySheetHost.addFolderAppGrid(
    container: LinearLayout,
    apps: List<AppEntry>,
    columns: Int,
    appearance: dev.qualbyy.drdlauncher.data.AppearanceConfig,
    palette: ResolvedPalette,
    iconManager: AppIconManager?,
    scope: CoroutineScope?,
    iconTint: Int,
    onLaunchApp: (AppEntry) -> Unit,
    onLongClickApp: ((AppEntry) -> Unit)?
) {
    if (columns <= 1) {
        apps.forEach { app ->
            val row = sheet.metroRow(palette, appearance, app.label) {
                dismiss()
                onLaunchApp(app)
            }
            val titleTv = row.getChildAt(0) as? TextView
            if (titleTv != null) {
                if (app.isWorkProfile) {
                    titleTv.text = Ds.withWorkBadge(context, app.label, palette.sheetInk)
                }
                if (iconManager != null && scope != null) {
                    iconManager.attachIcon(titleTv, app, appearance, iconTint, scope, sizeDp = 22)
                }
            }
            if (onLongClickApp != null) {
                row.setOnLongClickListener {
                    Haptics.longPress(it)
                    onLongClickApp(app)
                    true
                }
            }
            container.addView(row)
        }
    } else {
        val grid = GridLayout(context).apply {
            columnCount = columns
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        apps.forEachIndexed { idx, app ->
            val tv = TextView(context).apply {
                text = if (app.isWorkProfile) Ds.withWorkBadge(context, app.label, palette.sheetInk) else app.label
                Ds.applySettingTitle(this, appearance, palette.sheetInk)
                textSize = if (columns >= 3) 14f else 16f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(Ds.TOUCH_MIN_DP)
                setPadding(dp(4), dp(8), dp(6), dp(8))
                if (iconManager != null && scope != null) {
                    iconManager.attachIcon(this, app, appearance, iconTint, scope, sizeDp = if (columns >= 3) 18 else 20)
                }
                setOnClickListener {
                    Haptics.tick(it)
                    dismiss()
                    onLaunchApp(app)
                }
                if (onLongClickApp != null) {
                    setOnLongClickListener {
                        Haptics.longPress(it)
                        onLongClickApp(app)
                        true
                    }
                }
            }
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(idx / columns),
                GridLayout.spec(idx % columns, 1f)
            ).apply {
                width = 0
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                marginEnd = if (idx % columns < columns - 1) dp(8) else 0
            }
            grid.addView(tv, lp)
        }
        container.addView(grid)
    }
}


internal fun OverlaySheetHost.presentFolderEditorSheet(
    store: LauncherStore,
    existing: AppFolder?,
    allApps: List<AppEntry>,
    push: Boolean = false,
    onSaved: () -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val scroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
    }
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(Ds.SPACE_LG), dp(4), dp(Ds.SPACE_LG), dp(24))
    }
    scroll.addView(root)
    val nameInput = sheet.metroInput(L10n.t("название папки", "folder name"), existing?.name ?: "", palette, appearance)
    root.addView(sheet.metroSectionLabel(L10n.t("название", "name"), palette, appearance))
    root.addView(nameInput)
    var selectedFolderCols = (existing?.columns ?: 1).coerceIn(1, 3)
    var selectedFolderIcon = existing?.icon ?: ""
    val selectedPkgs = (existing?.packages ?: emptyList()).toMutableList()
    val fColOpts = listOf(1, 2, 3)
    root.addView(sheet.metroSectionLabel(L10n.t("иконка папки", "folder icon", "icono de carpeta", "ordner-symbol", "icône du dossier", "文件夹图标"), palette, appearance))
    root.addView(buildFolderIconPicker(selectedFolderIcon, palette, appearance) { nextIcon ->
        selectedFolderIcon = nextIcon
    })
    root.addView(sheet.metroSectionLabel(L10n.t("колонки в папке", "folder columns", "columnas", "spalten", "colonnes", "文件夹列数"), palette, appearance))
    root.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            listOf(L10n.t("1 кол.", "1 col"), L10n.t("2 кол.", "2 col"), L10n.t("3 кол.", "3 col")),
            fColOpts.indexOf(selectedFolderCols).coerceAtLeast(0)
        ) { idx -> selectedFolderCols = fColOpts[idx] }
    )
    root.addView(sheet.metroSectionLabel(L10n.t("приложения в папке", "apps in folder"), palette, appearance))
    fun appsSummary(): String =
        if (selectedPkgs.isEmpty()) L10n.t("нажми, чтобы выбрать приложения", "tap to pick apps")
        else L10n.t("выбрано: ${selectedPkgs.size} · изменить список", "selected: ${selectedPkgs.size} · edit list")
    root.addView(
        sheet.metroRow(
            palette,
            appearance,
            L10n.t("выбрать приложения", "select apps"),
            appsSummary()
        ) { subTv ->
            showAppMultiPickerSheet(
                store = store,
                title = nameInput.text.toString().trim().ifBlank { L10n.t("приложения в папке", "apps in folder") },
                allApps = allApps,
                selectedKeys = selectedPkgs
            ) {
                subTv?.text = appsSummary()
            }
        }
    )

    val actions = buildList<Pair<String, () -> Unit>> {
        if (existing != null) {
            add(L10n.delete to {
                store.deleteFolder(existing.id)
                onSaved()
                sheet.popOrDismiss()
            })
        }
        add(L10n.save to {
            val folder = AppFolder(
                id = existing?.id ?: java.util.UUID.randomUUID().toString().take(8),
                name = nameInput.text.toString().trim().ifBlank { L10n.folderDefault },
                packages = selectedPkgs.distinct(),
                columns = selectedFolderCols,
                icon = selectedFolderIcon
            )
            store.upsertFolder(folder)
            onSaved()
            sheet.popOrDismiss()
        })
    }

    sheet.presentFull(
        kicker = L10n.folderKicker,
        palette = palette,
        appearance = appearance,
        headerView = sheet.metroHeader(if (existing == null) L10n.t("новая папка", "new folder") else existing.name, palette, appearance),
        bodyView = scroll,
        footerActions = actions,
        push = push
    )
}


/** Dedicated full-screen multi-select app picker with search & clear button (Samsung Keyboard safe). */
internal fun OverlaySheetHost.showAppMultiPickerSheet(
    store: LauncherStore,
    title: String,
    allApps: List<AppEntry>,
    selectedKeys: MutableList<String>,
    onUpdated: () -> Unit
) {
    val appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(Ds.SPACE_LG), dp(4), dp(Ds.SPACE_LG), dp(12))
    }

    val searchRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    val searchInput = sheet.metroInput(L10n.searchHint, "", palette, appearance).apply {
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            bottomMargin = dp(8)
        }
    }
    val clearBtn = TextView(context).apply {
        text = "✕"
        Ds.applyLabel(this, appearance, palette.sheetInkMuted, 14f)
        minimumWidth = dp(44)
        minimumHeight = dp(44)
        gravity = Gravity.CENTER
        visibility = View.GONE
        setOnClickListener {
            Haptics.tick(it)
            searchInput.setText("")
        }
    }
    searchRow.addView(searchInput)
    searchRow.addView(clearBtn)
    root.addView(searchRow)

    val countLabel = TextView(context).apply {
        Ds.applyMicro(this, appearance, palette.accent)
        setPadding(0, 0, 0, dp(6))
    }
    root.addView(countLabel)

    val listScroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        isFocusableInTouchMode = false
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
    }
    val listCol = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        isFocusableInTouchMode = false
    }
    listScroll.addView(listCol)
    root.addView(listScroll)

    fun updateCount() {
        countLabel.text = L10n.t("выбрано: ${selectedKeys.size}", "selected: ${selectedKeys.size}")
    }

    fun renderApps(query: String) {
        updateCount()
        listCol.removeAllViews()
        val q = query.trim()
        val filtered = if (q.isEmpty()) {
            allApps.sortedByDescending { it.key in selectedKeys || (it.userSerial == 0L && it.packageName in selectedKeys) }
        } else {
            allApps.filter { SmartSearch.matchesApp(it.label, q) }
        }
        filtered.forEach { app ->
            val chosen = app.key in selectedKeys || (app.userSerial == 0L && app.packageName in selectedKeys)
            val rawLabel = if (chosen) "✓  ${app.label}" else app.label
            listCol.addView(
                sheet.metroRow(
                    palette,
                    appearance,
                    rawLabel,
                    if (chosen) L10n.t("выбрано", "selected") else null
                ) {
                    if (chosen) {
                        selectedKeys.remove(app.key)
                        if (app.userSerial == 0L) selectedKeys.remove(app.packageName)
                    } else if (app.key !in selectedKeys) {
                        selectedKeys.add(app.key)
                    }
                    onUpdated()
                    renderApps(searchInput.text.toString())
                }.also { row ->
                    if (app.isWorkProfile) {
                        (row.getChildAt(0) as? TextView)?.text = Ds.withWorkBadge(context, rawLabel, palette.sheetInk)
                    }
                }
            )
        }
    }
    renderApps("")
    searchInput.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            val q = s?.toString() ?: ""
            clearBtn.visibility = if (q.isNotEmpty()) View.VISIBLE else View.GONE
            searchInput.post { renderApps(q) }
        }
        override fun afterTextChanged(s: Editable?) {}
    })

    sheet.presentFull(
        kicker = L10n.appsTitle.uppercase(),
        palette = palette,
        appearance = appearance,
        headerView = sheet.metroHeader(title, palette, appearance),
        bodyView = root,
        footerActions = listOf(L10n.done to {
            onUpdated()
            sheet.popOrDismiss()
        }),
        push = true
    )
}


internal fun OverlaySheetHost.buildFolderIconPicker(
    initialIcon: String,
    palette: ResolvedPalette,
    appearance: dev.qualbyy.drdlauncher.data.AppearanceConfig,
    onSelected: (String) -> Unit
): View {
    var current = initialIcon
    val wrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val activeLabel = TextView(context).apply {
        text = FolderIconLibrary.resolve(current).displayLabel()
        Ds.applyMicro(this, appearance, palette.sheetInkMuted)
        setPadding(0, 0, 0, dp(6))
    }
    wrap.addView(activeLabel)

    val hScroll = android.widget.HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) }
    }
    val grid = GridLayout(context).apply {
        rowCount = 2
        orientation = GridLayout.VERTICAL
    }
    val cells = mutableListOf<Pair<FolderIconLibrary.Preset, FrameLayout>>()

    fun styleCells() {
        cells.forEach { (preset, cell) ->
            val active = preset.id == current
            cell.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(if (active) palette.accent else if (palette.isLightBackdrop) 0x0C000000 else 0x10FFFFFF)
                setStroke(1, if (active) palette.accent else palette.sheetHairline)
            }
            val fg = if (active) Ds.contrastInkFor(palette.accent) else palette.sheetInk
            val child = cell.getChildAt(0)
            if (child is android.widget.ImageView) {
                child.setImageDrawable(FolderIconLibrary.createDrawable(context, preset.id, fg, 20))
            } else if (child is TextView) {
                child.setTextColor(fg)
            }
        }
        activeLabel.text = FolderIconLibrary.resolve(current).displayLabel()
    }

    val cellSize = dp(44)
    val gap = dp(4)
    FolderIconLibrary.Preset.entries.forEach { preset ->
        val cell = FrameLayout(context).apply {
            layoutParams = GridLayout.LayoutParams().apply {
                width = cellSize
                height = cellSize
                setMargins(0, 0, gap, gap)
            }
            if (preset == FolderIconLibrary.Preset.NONE) {
                addView(TextView(context).apply {
                    text = "—"
                    Ds.applyLabel(this, appearance, palette.sheetInk, 14f)
                    gravity = Gravity.CENTER
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            } else {
                addView(android.widget.ImageView(context).apply {
                    scaleType = android.widget.ImageView.ScaleType.CENTER
                    setImageDrawable(FolderIconLibrary.createDrawable(context, preset.id, palette.sheetInk, 20))
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            setOnClickListener {
                Haptics.tick(it)
                current = preset.id
                styleCells()
                onSelected(preset.id)
            }
        }
        cells.add(preset to cell)
        grid.addView(cell)
    }
    styleCells()
    hScroll.addView(grid)
    wrap.addView(hScroll)
    return wrap
}

