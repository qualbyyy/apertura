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


internal fun OverlaySheetHost.presentSettingsHub(
    store: LauncherStore,
    aiClient: AiClient,
    scope: CoroutineScope,
    renderer: WidgetRenderer,
    allApps: List<AppEntry>,
    iconManager: AppIconManager? = null,
    weatherRepo: WeatherRepository? = null,
    onRequestLocation: (((Boolean) -> Unit) -> Unit)? = null,
    onPickPhoto: ((Uri) -> Unit) -> Unit,
    onPickFont: ((Uri) -> Unit) -> Unit,
    onPickTextFile: ((Uri) -> Unit) -> Unit,
    onPickSystemWidget: (((Int, String) -> Unit) -> Unit)? = null,
    onDeleteSystemWidget: ((Int) -> Unit)? = null,
    onExportHtml: (fileName: String, html: String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onModeChanged: () -> Unit,
    onWallpaperChanged: () -> Unit,
    onScrimChanged: ((Float) -> Unit)? = null,
    onAppearanceChanged: () -> Unit,
    onWidgetsChanged: () -> Unit,
    onRelaunchOnboarding: () -> Unit,
    initialTab: Int = 0,
    initialScrollY: Int = 0,
    animate: Boolean = true
) {
    var appearance = store.getAppearance()
    val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)

    fun reopenAt(tab: Int) {
        val savedScroll = sheet.currentPivotScrollY()
        showSettingsHub(
            store = store,
            aiClient = aiClient,
            scope = scope,
            renderer = renderer,
            allApps = allApps,
            iconManager = iconManager,
            weatherRepo = weatherRepo,
            onRequestLocation = onRequestLocation,
            onPickPhoto = onPickPhoto,
            onPickFont = onPickFont,
            onPickTextFile = onPickTextFile,
            onPickSystemWidget = onPickSystemWidget,
            onDeleteSystemWidget = onDeleteSystemWidget,
            onExportHtml = onExportHtml,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            onModeChanged = onModeChanged,
            onWallpaperChanged = onWallpaperChanged,
            onScrimChanged = onScrimChanged,
            onAppearanceChanged = onAppearanceChanged,
            onWidgetsChanged = onWidgetsChanged,
            onRelaunchOnboarding = onRelaunchOnboarding,
            initialTab = tab,
            initialScrollY = savedScroll,
            animate = false
        )
    }

    var currentActiveTab = initialTab
    var pendingHubRefresh = false

    // TAB 0: главная
    val homeTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    homeTab.addView(sheet.metroRow(palette, appearance, L10n.newWidget, L10n.t("создать или сгенерировать через AI", "create or generate with AI")) {
        showWidgetStudio(
            store = store,
            aiClient = aiClient,
            scope = scope,
            renderer = renderer,
            installedApps = allApps,
            existing = null,
            weatherRepo = weatherRepo,
            onRequestLocation = onRequestLocation,
            onPickPhoto = onPickPhoto,
            onPickTextFile = onPickTextFile,
            onExportHtml = onExportHtml,
            onSaved = {
                pendingHubRefresh = true
                onWidgetsChanged()
            },
            push = true,
            onPickSystemWidget = onPickSystemWidget,
            onDeleteSystemWidget = onDeleteSystemWidget
        )
    })

    homeTab.addView(sheet.metroSectionLabel(L10n.gesturesSection, palette, appearance))
    val dblActions = DoubleTapAction.entries
    homeTab.addView(sheet.metroSectionLabel(L10n.doubleTapLabel, palette, appearance).apply {
        setPadding(0, dp(6), 0, dp(4))
    })
    homeTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            dblActions.map { it.label },
            dblActions.indexOf(appearance.doubleTapAction)
        ) { idx ->
            appearance = appearance.copy(doubleTapAction = dblActions[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    val swipeDowns = SwipeDownAction.entries
    homeTab.addView(sheet.metroSectionLabel(L10n.swipeDownLabel, palette, appearance).apply {
        setPadding(0, dp(8), 0, dp(4))
    })
    homeTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            swipeDowns.map { it.label },
            swipeDowns.indexOf(appearance.swipeDownAction)
        ) { idx ->
            appearance = appearance.copy(swipeDownAction = swipeDowns[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    homeTab.addView(sheet.metroSectionLabel(L10n.t("прокрутка виджетов", "widget scroll"), palette, appearance))
    val scrolls = ScrollDirection.entries
    homeTab.addView(
        sheet.metroOptionStrip(palette, appearance, scrolls.map { it.label.lowercase() }, scrolls.indexOf(appearance.scrollDirection)) { idx ->
            appearance = appearance.copy(scrollDirection = scrolls[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    homeTab.addView(sheet.metroSectionLabel(L10n.homeAlignment, palette, appearance))
    val aligns = HomeAlignment.entries
    homeTab.addView(
        sheet.metroOptionStrip(palette, appearance, aligns.map { it.label.lowercase() }, aligns.indexOf(appearance.homeAlignment)) { idx ->
            appearance = appearance.copy(homeAlignment = aligns[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    homeTab.addView(sheet.metroSectionLabel(L10n.appTextSizeLabel, palette, appearance))
    val scales = AppTextScale.entries
    homeTab.addView(
        sheet.metroOptionStrip(palette, appearance, scales.map { it.label }, scales.indexOf(appearance.appTextScale)) { idx ->
            appearance = appearance.copy(appTextScale = scales[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    homeTab.addView(sheet.metroSectionLabel(L10n.miniWidgetsCountLabel, palette, appearance))
    val miniLimits = listOf(2, 4, 6)
    val curLimitIdx = miniLimits.indexOfFirst { it >= appearance.miniWidgetLimit }.let { if (it < 0) 2 else it }
    homeTab.addView(
        sheet.metroOptionStrip(palette, appearance, miniLimits.map { it.toString() }, curLimitIdx) { idx ->
            appearance = appearance.copy(miniWidgetLimit = miniLimits[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    homeTab.addView(sheet.metroSectionLabel(L10n.homeSpacerSection, palette, appearance))
    val spacerHeightWrap = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = if (appearance.homeSpacerEnabled) View.VISIBLE else View.GONE
    }
    homeTab.addView(
        sheet.metroToggleRow(palette, appearance, L10n.homeSpacerToggle, appearance.homeSpacerEnabled) { on ->
            appearance = appearance.copy(homeSpacerEnabled = on)
            store.saveAppearance(appearance)
            spacerHeightWrap.visibility = if (on) View.VISIBLE else View.GONE
            onAppearanceChanged()
        }
    )
    spacerHeightWrap.addView(sheet.metroSectionLabel(L10n.homeSpacerHeight, palette, appearance))
    spacerHeightWrap.addView(
        sheet.metroSlider(
            palette = palette,
            appearance = appearance,
            min = 5f,
            max = 45f,
            initial = appearance.homeSpacerHeightPct.coerceIn(5, 45).toFloat(),
            tickStep = 5f,
            valueFormatter = { "${it.toInt()}%" },
            resetValue = 25f,
            onChangeFinished = { pct ->
                appearance = appearance.copy(homeSpacerHeightPct = pct.toInt().coerceIn(5, 45))
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        ) { pct ->
            appearance = appearance.copy(homeSpacerHeightPct = pct.toInt().coerceIn(5, 45))
        }
    )
    homeTab.addView(spacerHeightWrap)

    homeTab.addView(sheet.metroSectionLabel(L10n.pinnedColsLabel, palette, appearance))
    val pinnedCols = listOf(1, 2)
    homeTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            listOf(L10n.t("1 колонка", "1 column"), L10n.t("2 колонки", "2 columns")),
            pinnedCols.indexOf(appearance.pinnedColumns).coerceAtLeast(0)
        ) { idx ->
            appearance = appearance.copy(pinnedColumns = pinnedCols[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    val pinnedPkgs = store.getPinnedPackages()
    val pinnedResolved = pinnedPkgs.mapNotNull { key ->
        allApps.firstOrNull { it.key == key || it.packageName == key }
    }
    if (pinnedResolved.isNotEmpty()) {
        homeTab.addView(sheet.metroSectionLabel(L10n.pinnedOrderLabel, palette, appearance))
        homeTab.addView(
            sheet.metroDraggableList(
                palette = palette,
                items = pinnedResolved,
                buildContent = { app ->
                    TextView(context).apply {
                        text = if (app.isWorkProfile) Ds.withWorkBadge(context, app.label, palette.sheetInk) else app.label
                        Ds.applySettingTitle(this, appearance, palette.sheetInk)
                        setPadding(0, dp(10), 0, dp(10))
                    }
                },
                buildTrailing = { app ->
                    TextView(context).apply {
                        text = "✕"
                        Ds.applyLabel(this, appearance, palette.sheetInkMuted, 14f)
                        minimumWidth = dp(40)
                        minimumHeight = dp(Ds.TOUCH_MIN_DP)
                        gravity = Gravity.CENTER
                        setOnClickListener {
                            Haptics.tick(it)
                            val pinKey = if (app.key in store.getPinnedPackages()) app.key else app.packageName
                            store.togglePin(pinKey)
                            onWidgetsChanged()
                            reopenAt(0)
                        }
                    }
                },
                onReordered = { reordered ->
                    val currentPins = store.getPinnedPackages()
                    val keys = reordered.map { app ->
                        if (app.key in currentPins) app.key else app.packageName
                    }
                    store.reorderPinned(keys)
                    onWidgetsChanged()
                }
            )
        )
    }

    val folders = store.getFolders()
    homeTab.addView(sheet.metroSectionLabel(L10n.homeFoldersLabel, palette, appearance))
    homeTab.addView(
        sheet.metroRow(palette, appearance, L10n.t("+ создать папку", "+ new folder"), L10n.t("сгруппировать закреплённые приложения", "group pinned apps")) {
            showFolderEditorSheet(store, null, allApps, push = true) {
                pendingHubRefresh = true
                onWidgetsChanged()
            }
        }
    )
    folders.forEach { folder ->
        homeTab.addView(
            sheet.metroRow(palette, appearance, folder.name, L10n.t("приложений: ${folder.packages.size}", "apps: ${folder.packages.size}")) {
                showFolderEditorSheet(store, folder, allApps, push = true) {
                    pendingHubRefresh = true
                    onWidgetsChanged()
                }
            }
        )
    }

    // TAB 1: стиль
    val styleTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    styleTab.addView(sheet.metroSectionLabel(L10n.fontSection, palette, appearance))
    val fonts = FontProfile.entries
    styleTab.addView(
        sheet.metroOptionStrip(palette, appearance, fonts.map { it.label }, fonts.indexOf(appearance.fontProfile)) { idx ->
            val chosen = fonts[idx]
            if (chosen == FontProfile.CUSTOM && appearance.customFontPath.isBlank()) {
                onPickFont { uri ->
                    scope.launch(Dispatchers.Main) {
                        val p = withContext(Dispatchers.IO) { store.importFont(uri) }
                        if (p != null) {
                            appearance = appearance.copy(fontProfile = FontProfile.CUSTOM, customFontPath = p)
                            store.saveAppearance(appearance)
                            onAppearanceChanged()
                            reopenAt(1)
                        } else {
                            MetroNotice.show(L10n.t("не удалось загрузить .ttf/.otf", "failed to load .ttf/.otf"))
                        }
                    }
                }
            } else {
                appearance = appearance.copy(fontProfile = chosen)
                store.saveAppearance(appearance)
                onAppearanceChanged()
                reopenAt(1)
            }
        }
    )
    styleTab.addView(
        sheet.metroRow(palette, appearance, L10n.t("загрузить свой шрифт", "import custom font"), L10n.t("форматы .ttf / .otf", ".ttf / .otf formats")) {
            onPickFont { uri ->
                scope.launch(Dispatchers.Main) {
                    val p = withContext(Dispatchers.IO) { store.importFont(uri) }
                    if (p != null) {
                        appearance = appearance.copy(fontProfile = FontProfile.CUSTOM, customFontPath = p)
                        store.saveAppearance(appearance)
                        onAppearanceChanged()
                        reopenAt(1)
                        MetroNotice.show(L10n.t("шрифт применён", "font applied"))
                    }
                }
            }
        }
    )

    styleTab.addView(sheet.metroSectionLabel(L10n.accentSection, palette, appearance))
    styleTab.addView(
        sheet.metroAccentPicker(palette, appearance, appearance.accentPreset) { preset ->
            appearance = appearance.copy(accentPreset = preset)
            store.saveAppearance(appearance)
            onAppearanceChanged()
            reopenAt(1)
        }
    )

    styleTab.addView(sheet.metroSectionLabel(L10n.surfaceSection, palette, appearance))
    val surfaces = SurfaceStyle.entries
    styleTab.addView(
        sheet.metroOptionStrip(palette, appearance, surfaces.map { it.label.lowercase() }, surfaces.indexOf(appearance.surfaceStyle)) { idx ->
            appearance = appearance.copy(surfaceStyle = surfaces[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    styleTab.addView(sheet.metroSectionLabel(L10n.contrastSection, palette, appearance))
    val contrasts = ContrastMode.entries
    styleTab.addView(
        sheet.metroOptionStrip(palette, appearance, contrasts.map { it.label.lowercase() }, contrasts.indexOf(appearance.contrastMode)) { idx ->
            appearance = appearance.copy(contrastMode = contrasts[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
            reopenAt(1)
        }
    )

    styleTab.addView(
        sheet.metroToggleRow(palette, appearance, L10n.showStatusBarLabel, appearance.showStatusBar) { on ->
            appearance = appearance.copy(showStatusBar = on)
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    // App icons configuration (single Monochrome mode + fallback & force-all toggles + auto-sync online packs)
    styleTab.addView(sheet.metroSectionLabel(L10n.appIconsSection, palette, appearance))
    val iconPosList = AppIconPosition.entries
    val iconDetailsWrap = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = if (appearance.appIconPosition != AppIconPosition.OFF) View.VISIBLE else View.GONE
    }
    styleTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            iconPosList.map { it.label },
            iconPosList.indexOf(appearance.appIconPosition)
        ) { idx ->
            appearance = appearance.copy(appIconPosition = iconPosList[idx])
            store.saveAppearance(appearance)
            iconDetailsWrap.visibility = if (appearance.appIconPosition != AppIconPosition.OFF) View.VISIBLE else View.GONE
            onAppearanceChanged()
        }
    )

    val iconModes = AppIconMode.entries
    val onlinePackWrap = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = if (appearance.appIconMode == AppIconMode.ONLINE_PACK) View.VISIBLE else View.GONE
    }
    val monoOptionsWrap = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = if (appearance.appIconMode != AppIconMode.ORIGINAL) View.VISIBLE else View.GONE
    }

    fun autoSyncOnlineIfEmpty(pack: OnlineIconPack) {
        val mgr = iconManager ?: return
        scope.launch(Dispatchers.Main) {
            val count = withContext(Dispatchers.IO) { mgr.getIndexedCount(pack) }
            if (count > 0) return@launch
            MetroNotice.show(L10n.t("загружаю индекс ${pack.label}...", "loading ${pack.label} index..."))
            mgr.syncOnlineIndex(pack).onSuccess { synced ->
                MetroNotice.show(L10n.t("✓ ${pack.label}: $synced иконок", "✓ ${pack.label}: $synced icons"))
                onAppearanceChanged()
            }
        }
    }

    iconDetailsWrap.addView(sheet.metroSectionLabel(L10n.iconStyle, palette, appearance))
    iconDetailsWrap.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            iconModes.map { it.label },
            iconModes.indexOf(appearance.appIconMode)
        ) { idx ->
            appearance = appearance.copy(appIconMode = iconModes[idx])
            store.saveAppearance(appearance)
            onlinePackWrap.visibility = if (appearance.appIconMode == AppIconMode.ONLINE_PACK) View.VISIBLE else View.GONE
            monoOptionsWrap.visibility = if (appearance.appIconMode != AppIconMode.ORIGINAL) View.VISIBLE else View.GONE
            onAppearanceChanged()
            if (appearance.appIconMode == AppIconMode.ONLINE_PACK) {
                autoSyncOnlineIfEmpty(appearance.appIconOnlinePack)
            }
        }
    )

    monoOptionsWrap.addView(
        sheet.metroToggleRow(palette, appearance, L10n.iconFallbackForced, appearance.appIconNativeFallbackForced) { on ->
            appearance = appearance.copy(appIconNativeFallbackForced = on)
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )
    monoOptionsWrap.addView(
        sheet.metroToggleRow(palette, appearance, L10n.iconForceAllMono, appearance.appIconForceAllMono) { on ->
            appearance = appearance.copy(appIconForceAllMono = on)
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )
    monoOptionsWrap.addView(
        sheet.metroToggleRow(palette, appearance, L10n.iconUseAccent, appearance.appIconUseAccent) { on ->
            appearance = appearance.copy(appIconUseAccent = on)
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )
    iconDetailsWrap.addView(monoOptionsWrap)

    val packs = OnlineIconPack.entries
    onlinePackWrap.addView(sheet.metroSectionLabel(L10n.onlinePack, palette, appearance))
    onlinePackWrap.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            packs.map { it.label },
            packs.indexOf(appearance.appIconOnlinePack)
        ) { idx ->
            appearance = appearance.copy(appIconOnlinePack = packs[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
            autoSyncOnlineIfEmpty(appearance.appIconOnlinePack)
        }
    )
    val cachedCount = iconManager?.getCachedIndexedCount(appearance.appIconOnlinePack)
    val syncRow = sheet.metroRow(
        palette,
        appearance,
        L10n.syncIconIndex,
        if ((cachedCount ?: 0) > 0) L10n.t("в индексе: $cachedCount приложений", "indexed: $cachedCount apps") else L10n.t("скачать базу иконок из интернета", "download online icon index")
    ) { subTv ->
        val mgr = iconManager ?: return@metroRow
        subTv?.text = L10n.t("загружаю индекс ${appearance.appIconOnlinePack.label}...", "loading ${appearance.appIconOnlinePack.label} index...")
        scope.launch(Dispatchers.Main) {
            mgr.syncOnlineIndex(appearance.appIconOnlinePack)
                .onSuccess { count ->
                    subTv?.text = L10n.t("✓ в индексе: $count приложений", "✓ indexed: $count apps")
                    Haptics.confirm(styleTab)
                    onAppearanceChanged()
                }
                .onFailure { err ->
                    subTv?.text = "${L10n.t("ошибка", "error")}: ${err.message}"
                }
        }
    }
    onlinePackWrap.addView(syncRow)
    if (cachedCount == null && iconManager != null) {
        val packToCheck = appearance.appIconOnlinePack
        val subTv = syncRow.getChildAt(1) as? TextView
        scope.launch(Dispatchers.Main) {
            val c = withContext(Dispatchers.IO) { iconManager.getIndexedCount(packToCheck) }
            if (c > 0 && appearance.appIconOnlinePack == packToCheck) {
                subTv?.text = L10n.t("в индексе: $c приложений", "indexed: $c apps")
            }
        }
    }
    iconDetailsWrap.addView(onlinePackWrap)
    styleTab.addView(iconDetailsWrap)

    // TAB 2: обои
    val wallpaperTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    wallpaperTab.addView(sheet.metroRow(palette, appearance, L10n.t("выбрать фото из галереи", "pick photo from gallery"), L10n.t("установить собственное изображение фоном", "set a custom background image")) {
        onPickPhoto { uri ->
            scope.launch(Dispatchers.Main) {
                val path = withContext(Dispatchers.IO) { store.importImage(uri, "wall") }
                if (path != null) {
                    val cur = store.getWallpaperConfig()
                    store.saveWallpaperConfig(cur.copy(customImagePath = path))
                    onWallpaperChanged()
                    reopenAt(2)
                }
            }
        }
    })
    wallpaperTab.addView(sheet.metroRow(palette, appearance, L10n.t("системные обои", "system wallpaper"), L10n.t("использовать обои Android с параллаксом", "use Android wallpaper with parallax")) {
        val cur = store.getWallpaperConfig()
        store.saveWallpaperConfig(cur.copy(customImagePath = ""))
        onWallpaperChanged()
        reopenAt(2)
    })

    wallpaperTab.addView(sheet.metroSectionLabel(L10n.t("затемнение меню и папок", "menu & folder opacity", "opacidad de menús", "menü-deckkraft", "opacité des menus", "菜单与文件夹不透明度"), palette, appearance))
    wallpaperTab.addView(
        sheet.metroSlider(
            palette = palette,
            appearance = appearance,
            min = 0.30f,
            max = 0.98f,
            initial = appearance.overlayOpacity,
            tickStep = 0.08f,
            resetValue = 0.88f,
            onChangeFinished = { opacity ->
                appearance = appearance.copy(overlayOpacity = opacity)
                store.saveAppearance(appearance)
                val liveBg = WallpaperThemeEngine.sheetBgColor(palette.isLightBackdrop, opacity)
                sheet.updateSheetBackground(liveBg)
                onScrimChanged?.invoke(opacity)
            }
        ) { opacity ->
            val liveBg = WallpaperThemeEngine.sheetBgColor(palette.isLightBackdrop, opacity)
            sheet.updateSheetBackground(liveBg)
            onScrimChanged?.invoke(opacity)
        }
    )

    var lastCommittedScrim = store.getWallpaperConfig().scrimAlpha
    wallpaperTab.addView(sheet.metroSectionLabel(L10n.t("затемнение обоев", "wallpaper dim", "oscurecer fondo", "hintergrund abdunkeln", "assombrir le fond", "壁纸压暗"), palette, appearance))
    wallpaperTab.addView(
        sheet.metroSlider(
            palette = palette,
            appearance = appearance,
            min = 0f,
            max = 0.85f,
            initial = lastCommittedScrim,
            tickStep = 0.10f,
            onChangeFinished = { alpha ->
                val crossedThreshold = (lastCommittedScrim < 0.45f) != (alpha < 0.45f)
                lastCommittedScrim = alpha
                val cur = store.getWallpaperConfig()
                store.saveWallpaperConfig(cur.copy(scrimAlpha = alpha))
                if (crossedThreshold && appearance.contrastMode == ContrastMode.AUTO) {
                    onWallpaperChanged()
                    reopenAt(2)
                } else {
                    onWallpaperChanged()
                }
            }
        ) { _ ->
            // Applied on release in onChangeFinished to avoid 60fps page rebuilds
        }
    )
    wallpaperTab.addView(
        sheet.metroToggleRow(palette, appearance, L10n.t("размытие под меню", "blur behind menus"), appearance.blurEnabled) { on ->
            appearance = appearance.copy(blurEnabled = on)
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )

    // TAB 3: виджеты
    val widgetsTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    widgetsTab.addView(
        sheet.metroButton(L10n.createWidget, palette, appearance, primary = true) {
            showWidgetStudio(
                store = store,
                aiClient = aiClient,
                scope = scope,
                renderer = renderer,
                installedApps = allApps,
                existing = null,
                weatherRepo = weatherRepo,
                onRequestLocation = onRequestLocation,
                onPickPhoto = onPickPhoto,
                onPickTextFile = onPickTextFile,
                onExportHtml = onExportHtml,
                onSaved = {
                    pendingHubRefresh = true
                    onWidgetsChanged()
                },
                push = true,
                onPickSystemWidget = onPickSystemWidget,
                onDeleteSystemWidget = onDeleteSystemWidget
            )
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(Ds.TOUCH_MIN_DP)
            ).apply { bottomMargin = dp(8) }
        }
    )
    val allWidgets = store.getWidgets()
    val miniList = allWidgets.filter { it.placement == WidgetPlacement.MINI }
    val boardList = allWidgets.filter { it.placement == WidgetPlacement.BOARD }
    val fullList = allWidgets.filter { it.placement == WidgetPlacement.FULLSCREEN }

    fun addDraggableWidgetGroup(placement: WidgetPlacement, list: List<WidgetItem>) {
        widgetsTab.addView(
            sheet.metroDraggableList(
                palette = palette,
                items = list,
                buildContent = { w ->
                    sheet.metroRow(
                        palette,
                        appearance,
                        w.title.lowercase(),
                        w.kind.label.lowercase()
                    ) {
                        showWidgetStudio(
                            store = store,
                            aiClient = aiClient,
                            scope = scope,
                            renderer = renderer,
                            installedApps = allApps,
                            existing = w,
                            weatherRepo = weatherRepo,
                            onRequestLocation = onRequestLocation,
                            onPickPhoto = onPickPhoto,
                            onPickTextFile = onPickTextFile,
                            onExportHtml = onExportHtml,
                            onSaved = {
                                pendingHubRefresh = true
                                onWidgetsChanged()
                            },
                            push = true,
                            onPickSystemWidget = onPickSystemWidget,
                            onDeleteSystemWidget = onDeleteSystemWidget
                        )
                    }
                },
                onReordered = { reordered ->
                    store.reorderPlacementGroup(placement, reordered.map { it.id })
                    onWidgetsChanged()
                }
            )
        )
    }

    if (miniList.isNotEmpty()) {
        widgetsTab.addView(sheet.metroSectionLabel(L10n.t("мини-виджеты (главный экран)", "mini widgets (home screen)"), palette, appearance))
        addDraggableWidgetGroup(WidgetPlacement.MINI, miniList)
    }
    if (boardList.isNotEmpty()) {
        widgetsTab.addView(sheet.metroSectionLabel(L10n.t("экран виджетов", "widget board"), palette, appearance))
        addDraggableWidgetGroup(WidgetPlacement.BOARD, boardList)
    }
    if (fullList.isNotEmpty()) {
        widgetsTab.addView(sheet.metroSectionLabel(L10n.t("полноэкранные страницы", "fullscreen pages"), palette, appearance))
        addDraggableWidgetGroup(WidgetPlacement.FULLSCREEN, fullList)
    }

    widgetsTab.addView(sheet.metroSectionLabel(L10n.t("экран виджетов · сетка", "widget board · grid"), palette, appearance))
    val colOpts = listOf(2, 3, 4, 6)
    widgetsTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            colOpts.map { L10n.t("$it кол.", "$it col") },
            colOpts.indexOf(appearance.boardColumns).coerceAtLeast(0)
        ) { idx ->
            appearance = appearance.copy(boardColumns = colOpts[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
        }
    )
    widgetsTab.addView(sheet.metroSectionLabel(L10n.t("высота карточек экрана виджетов", "board card height"), palette, appearance))
    widgetsTab.addView(
        sheet.metroSlider(
            palette = palette,
            appearance = appearance,
            min = 48f,
            max = 220f,
            initial = appearance.boardCardHeightDp.toFloat(),
            tickStep = 12f,
            valueFormatter = { "${it.toInt()} dp" },
            resetValue = 124f,
            onChangeFinished = { h ->
                appearance = appearance.copy(boardCardHeightDp = h.toInt().coerceIn(48, 220))
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        ) { h ->
            appearance = appearance.copy(boardCardHeightDp = h.toInt().coerceIn(48, 220))
        }
    )
    widgetsTab.addView(sheet.metroSectionLabel(L10n.t("отступы сетки экрана виджетов", "board grid gap"), palette, appearance))
    widgetsTab.addView(
        sheet.metroSlider(
            palette = palette,
            appearance = appearance,
            min = 0f,
            max = 16f,
            initial = appearance.boardGapDp.toFloat(),
            tickStep = 2f,
            valueFormatter = { "${it.toInt()} dp" },
            resetValue = 6f,
            onChangeFinished = { gap ->
                appearance = appearance.copy(boardGapDp = gap.toInt().coerceIn(0, 16))
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        ) { gap ->
            appearance = appearance.copy(boardGapDp = gap.toInt().coerceIn(0, 16))
        }
    )

    // TAB 4: ai
    val aiTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val currentAi = store.getAiConfig()
    var selectedAiIconPreset = currentAi.iconPreset
    var selectedAiCustomIconPath = currentAi.customIconPath
    val baseUrlInput = sheet.metroInput("https://openrouter.ai/api/v1", currentAi.baseUrl, palette, appearance)
    val apiKeyInput = sheet.metroInput(L10n.t("sk-... (шифруется в keystore)", "sk-... (encrypted in keystore)"), currentAi.apiKey, palette, appearance, password = true)
    val modelInput = sheet.metroInput("openai/gpt-4o-mini", currentAi.model, palette, appearance)
    val sysPromptInput = sheet.metroInput(L10n.t("системный промпт", "system prompt"), currentAi.systemPrompt, palette, appearance, multiline = true)

    val presets = listOf(
        Triple("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
        Triple("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
        Triple("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
        Triple("Ollama", "http://192.168.1.2:11434/v1", "llama3.2")
    )
    val initialPresetIdx = presets.indexOfFirst {
        currentAi.baseUrl.trim().trimEnd('/').equals(it.second, ignoreCase = true)
    }.coerceAtLeast(0)

    aiTab.addView(sheet.metroSectionLabel(L10n.t("провайдер ai", "ai provider"), palette, appearance))
    var refreshIconRef: (() -> Unit)? = null
    aiTab.addView(
        sheet.metroOptionStrip(palette, appearance, presets.map { it.first }, initialPresetIdx) { idx ->
            baseUrlInput.setText(presets[idx].second)
            modelInput.setText(presets[idx].third)
            refreshIconRef?.invoke()
        }
    )

    val iconPreviewBox = FrameLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12) }
    }
    val iconLabelTv = TextView(context).apply {
        Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
    }
    fun refreshAiIconPreview() {
        iconPreviewBox.removeAllViews()
        val draftAi = AiConfig(
            baseUrl = baseUrlInput.text.toString(),
            apiKey = apiKeyInput.text.toString(),
            model = modelInput.text.toString(),
            systemPrompt = sysPromptInput.text.toString(),
            iconPreset = selectedAiIconPreset,
            customIconPath = selectedAiCustomIconPath
        )
        iconPreviewBox.addView(
            AiProviderIconDrawable.createView(context, draftAi, palette.accent, dp(32)),
            FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER)
        )
        iconLabelTv.text = "${L10n.t("активная иконка", "active icon")}: ${draftAi.resolvedIconPreset().label}"
    }

    aiTab.addView(sheet.metroSectionLabel(L10n.t("иконка ai", "ai icon"), palette, appearance))
    val iconPreviewRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(4), 0, dp(6))
    }
    iconPreviewRow.addView(iconPreviewBox)
    iconPreviewRow.addView(iconLabelTv)
    aiTab.addView(iconPreviewRow)
    refreshIconRef = ::refreshAiIconPreview
    refreshAiIconPreview()

    val iconPresets = AiIconPreset.entries
    var selectAiIconStrip: ((Int) -> Unit)? = null
    aiTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            iconPresets.map { it.label },
            iconPresets.indexOf(selectedAiIconPreset),
            onControllerReady = { selectAiIconStrip = it }
        ) { idx ->
            val chosen = iconPresets[idx]
            if (chosen == AiIconPreset.CUSTOM && selectedAiCustomIconPath.isBlank()) {
                onPickPhoto { uri ->
                    scope.launch(Dispatchers.Main) {
                        val path = withContext(Dispatchers.IO) { store.importImage(uri, "ai_icon") }
                        if (path != null) {
                            selectedAiCustomIconPath = path
                            selectedAiIconPreset = AiIconPreset.CUSTOM
                            store.saveAiConfig(
                                store.getAiConfig().copy(
                                    iconPreset = selectedAiIconPreset,
                                    customIconPath = selectedAiCustomIconPath
                                )
                            )
                            refreshAiIconPreview()
                            onWidgetsChanged()
                        } else {
                            selectAiIconStrip?.invoke(iconPresets.indexOf(selectedAiIconPreset))
                        }
                    }
                }
            } else {
                selectedAiIconPreset = chosen
                store.saveAiConfig(
                    store.getAiConfig().copy(
                        iconPreset = selectedAiIconPreset,
                        customIconPath = selectedAiCustomIconPath
                    )
                )
                refreshAiIconPreview()
                onWidgetsChanged()
            }
        }
    )
    aiTab.addView(
        sheet.metroRow(
            palette,
            appearance,
            L10n.t("загрузить свою иконку", "import custom icon"),
            if (selectedAiCustomIconPath.isNotBlank()) File(selectedAiCustomIconPath).name else L10n.t("выбрать картинку из галереи", "pick image from gallery")
        ) { subTv ->
            onPickPhoto { uri ->
                scope.launch(Dispatchers.Main) {
                    val path = withContext(Dispatchers.IO) { store.importImage(uri, "ai_icon") }
                    if (path != null) {
                        selectedAiCustomIconPath = path
                        selectedAiIconPreset = AiIconPreset.CUSTOM
                        selectAiIconStrip?.invoke(iconPresets.indexOf(AiIconPreset.CUSTOM))
                        subTv?.text = File(path).name
                        store.saveAiConfig(
                            store.getAiConfig().copy(
                                iconPreset = selectedAiIconPreset,
                                customIconPath = selectedAiCustomIconPath
                            )
                        )
                        refreshAiIconPreview()
                        onWidgetsChanged()
                        MetroNotice.show(L10n.t("иконка AI обновлена", "AI icon updated"))
                    }
                }
            }
        }
    )
    aiTab.addView(sheet.metroSectionLabel("base url", palette, appearance))
    aiTab.addView(baseUrlInput)
    aiTab.addView(sheet.metroSectionLabel(L10n.t("api ключ", "api key"), palette, appearance))
    aiTab.addView(apiKeyInput)
    aiTab.addView(sheet.metroSectionLabel(L10n.t("модель", "model"), palette, appearance))
    aiTab.addView(modelInput)
    val fetchModelsBtn = sheet.metroButton(L10n.t("выбрать из списка провайдера", "pick from provider list"), palette, appearance, primary = false) {}
    fetchModelsBtn.setOnClickListener {
        Haptics.tick(it)
        val draftCfg = AiConfig(
            baseUrl = baseUrlInput.text.toString(),
            apiKey = apiKeyInput.text.toString(),
            model = modelInput.text.toString(),
            systemPrompt = sysPromptInput.text.toString()
        )
        fetchModelsBtn.isEnabled = false
        fetchModelsBtn.text = L10n.t("загружаю модели...", "loading models...")
        scope.launch(Dispatchers.Main) {
            val res = aiClient.fetchModels(draftCfg)
            fetchModelsBtn.isEnabled = true
            fetchModelsBtn.text = L10n.t("выбрать из списка провайдера", "pick from provider list")
            res.onSuccess { models ->
                if (models.isEmpty()) {
                    MetroNotice.show(L10n.t("провайдер вернул пустой список моделей", "provider returned an empty model list"))
                } else {
                    showModelPickerSheet(store, models, modelInput.text.toString()) { chosen ->
                        modelInput.setText(chosen)
                        refreshAiIconPreview()
                    }
                }
            }.onFailure { err ->
                MetroNotice.show(L10n.t("не удалось загрузить модели: ${err.message}", "failed to load models: ${err.message}"), longDuration = true)
            }
        }
    }
    aiTab.addView(fetchModelsBtn.apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(Ds.TOUCH_MIN_DP)
        ).apply { bottomMargin = dp(8) }
    })
    aiTab.addView(sheet.metroSectionLabel(L10n.t("системный промпт", "system prompt"), palette, appearance))
    aiTab.addView(sysPromptInput)

    val aiStatusView = TextView(context).apply {
        Ds.applySettingSub(this, appearance, palette.sheetInkSecondary)
        visibility = View.GONE
        setPadding(0, dp(4), 0, dp(8))
    }
    aiTab.addView(aiStatusView)

    val aiBtnRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(12) }
    }
    val testBtn = sheet.metroButton(L10n.t("проверить", "test"), palette, appearance, primary = false) {}
    testBtn.setOnClickListener {
        Haptics.tick(it)
        val draftCfg = AiConfig(
            baseUrl = baseUrlInput.text.toString(),
            apiKey = apiKeyInput.text.toString(),
            model = modelInput.text.toString(),
            systemPrompt = sysPromptInput.text.toString()
        )
        testBtn.isEnabled = false
        testBtn.text = L10n.t("проверка...", "testing...")
        aiStatusView.visibility = View.VISIBLE
        aiStatusView.setTextColor(palette.sheetInkSecondary)
        aiStatusView.text = L10n.t("отправляю тестовый запрос...", "sending test request...")
        scope.launch(Dispatchers.Main) {
            val res = aiClient.testConnection(draftCfg)
            testBtn.isEnabled = true
            testBtn.text = L10n.t("проверить", "test")
            res.onSuccess { ms ->
                aiStatusView.setTextColor(palette.accent)
                aiStatusView.text = L10n.t("подключение ок · ${ms} мс", "connected · ${ms} ms")
            }.onFailure { err ->
                aiStatusView.setTextColor(palette.danger)
                aiStatusView.text = "${L10n.t("ошибка", "error")}: ${err.message}"
            }
        }
    }
    val saveAiBtn = sheet.metroButton(L10n.save, palette, appearance, primary = true) {
        store.saveAiConfig(
            AiConfig(
                baseUrl = baseUrlInput.text.toString(),
                apiKey = apiKeyInput.text.toString(),
                model = modelInput.text.toString(),
                systemPrompt = sysPromptInput.text.toString(),
                iconPreset = selectedAiIconPreset,
                customIconPath = selectedAiCustomIconPath
            )
        )
        refreshAiIconPreview()
        onWidgetsChanged()
        MetroNotice.show(L10n.t("настройки ai сохранены", "AI settings saved"))
    }
    aiBtnRow.addView(testBtn.apply {
        layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f).apply { marginEnd = dp(10) }
    })
    aiBtnRow.addView(saveAiBtn.apply {
        layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f)
    })
    aiTab.addView(aiBtnRow)

    aiTab.addView(sheet.metroRow(palette, appearance, L10n.t("очистить историю AI-чата", "clear AI chat history"), L10n.t("начать диалог на AI-экране с чистого листа", "start a fresh AI conversation")) {
        renderer.clearAiChatHistory()
        onWidgetsChanged()
        MetroNotice.show(L10n.t("история очищена", "history cleared"))
    })

    // TAB 5: система
    val systemTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    systemTab.addView(sheet.metroSectionLabel(L10n.t("список приложений и поиск", "app drawer & search"), palette, appearance))
    systemTab.addView(
        sheet.metroToggleRow(palette, appearance, L10n.t("клавиатура при открытии списка", "open keyboard with drawer"), appearance.autoOpenKeyboard) { on ->
            appearance = appearance.copy(autoOpenKeyboard = on)
            store.saveAppearance(appearance)
        }
    )
    systemTab.addView(
        sheet.metroToggleRow(palette, appearance, L10n.t("автозапуск при 1 совпадении", "auto-launch single match"), appearance.autoLaunchSingle) { on ->
            appearance = appearance.copy(autoLaunchSingle = on)
            store.saveAppearance(appearance)
        }
    )
    systemTab.addView(
        sheet.metroToggleRow(palette, appearance, L10n.t("калькулятор в строке поиска", "calculator in search bar"), appearance.searchCalculator) { on ->
            appearance = appearance.copy(searchCalculator = on)
            store.saveAppearance(appearance)
        }
    )
    val hiddenPkgs = store.getHiddenPackages()
    systemTab.addView(
        sheet.metroRow(
            palette,
            appearance,
            L10n.t("скрытые приложения", "hidden apps"),
            if (hiddenPkgs.isEmpty()) L10n.t("нет скрытых", "none hidden") else L10n.t("скрыто: ${hiddenPkgs.size} · выбрать для возврата", "hidden: ${hiddenPkgs.size} · tap to restore")
        ) {
            if (hiddenPkgs.isEmpty()) {
                MetroNotice.show(L10n.t("скрытых приложений нет", "no hidden apps"))
            } else {
                showHiddenAppsSheet(store, allApps, onChanged = {
                    pendingHubRefresh = true
                    onWidgetsChanged()
                })
            }
        }
    )

    systemTab.addView(sheet.metroSectionLabel(L10n.t("уведомления и медиа", "notifications & media"), palette, appearance))
    val badgeStyles = NotificationBadgeStyle.entries
    systemTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            badgeStyles.map { it.label },
            badgeStyles.indexOf(appearance.notificationBadgeStyle)
        ) { idx ->
            appearance = appearance.copy(notificationBadgeStyle = badgeStyles[idx])
            store.saveAppearance(appearance)
            onAppearanceChanged()
            if (badgeStyles[idx] != NotificationBadgeStyle.OFF && !AperturaNotificationService.isEnabled(context)) {
                MetroNotice.show(L10n.t("разреши доступ к уведомлениям ниже", "allow notification access below"))
            }
        }
    )
    val notifGranted = AperturaNotificationService.isEnabled(context)
    val notifRow = sheet.metroRow(
        palette,
        appearance,
        L10n.t("доступ к уведомлениям", "notification access"),
        if (notifGranted) L10n.notifEnabledSub else L10n.notifDisabledSub
    ) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }
    val notifSubTv = notifRow.getChildAt(1) as? TextView
    refreshNotifStatusAction = {
        val enabledNow = AperturaNotificationService.isEnabled(context)
        notifSubTv?.text = if (enabledNow) L10n.notifEnabledSub else L10n.notifDisabledSub
    }
    systemTab.addView(notifRow)

    systemTab.addView(sheet.metroSectionLabel(L10n.t("тактильная вибрация", "haptic feedback"), palette, appearance))
    val hapticLevels = HapticStrength.entries
    systemTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            hapticLevels.map { it.label },
            hapticLevels.indexOf(appearance.hapticStrength)
        ) { idx ->
            val chosen = hapticLevels[idx]
            appearance = appearance.copy(
                hapticStrength = chosen,
                hapticsEnabled = chosen != HapticStrength.OFF
            )
            Haptics.strength = chosen
            store.saveAppearance(appearance)
            if (chosen != HapticStrength.OFF) {
                Haptics.confirm(systemTab)
            }
        }
    )

    systemTab.addView(sheet.metroSectionLabel(L10n.t("бэкап и сброс", "backup & reset"), palette, appearance))
    systemTab.addView(sheet.metroRow(palette, appearance, L10n.t("экспорт настроек и виджетов (.json)", "export settings & widgets (.json)"), L10n.t("api-ключ не включается ради безопасности", "api key is excluded for security")) {
        onExportBackup()
    })
    systemTab.addView(sheet.metroRow(palette, appearance, L10n.t("импорт из бэкапа (.json)", "import from backup (.json)"), L10n.t("восстановить стиль, приложения и виджеты", "restore style, apps & widgets")) {
        onImportBackup()
    })

    var armedReset = false
    systemTab.addView(
        sheet.metroRow(palette, appearance, L10n.t("сбросить виджеты к стандартным", "reset default widgets"), L10n.t("вернёт исходный набор мини и полноэкранных виджетов", "restores starter mini & fullscreen widgets"), isDanger = true) { subTv ->
            if (!armedReset) {
                armedReset = true
                subTv?.text = L10n.t("нажми ещё раз в течение 3 сек для подтверждения", "tap again within 3s to confirm")
                subTv?.postDelayed({
                    armedReset = false
                    subTv.text = L10n.t("вернёт исходный набор мини и полноэкранных виджетов", "restores starter mini & fullscreen widgets")
                }, 3000L)
            } else {
                armedReset = false
                store.resetDefaultWidgets()
                onWidgetsChanged()
                MetroNotice.show(L10n.t("виджеты сброшены", "widgets reset"))
                reopenAt(5)
            }
        }
    )

    systemTab.addView(sheet.metroSectionLabel(L10n.languageSection, palette, appearance))
    val langs = AppLanguage.entries
    systemTab.addView(
        sheet.metroOptionStrip(
            palette,
            appearance,
            langs.map { it.label },
            langs.indexOf(appearance.language).coerceAtLeast(0)
        ) { idx ->
            val chosen = langs[idx]
            appearance = appearance.copy(language = chosen)
            L10n.apply(chosen)
            store.saveAppearance(appearance)
            onAppearanceChanged()
            reopenAt(5)
        }
    )

    systemTab.addView(sheet.metroSectionLabel(L10n.t("система Android", "Android system"), palette, appearance))
    systemTab.addView(sheet.metroRow(palette, appearance, L10n.t("стартовая настройка", "onboarding wizard"), L10n.t("пройти мастер запуска заново", "run setup wizard again")) {
        dismiss()
        onRelaunchOnboarding()
    })
    systemTab.addView(sheet.metroRow(palette, appearance, L10n.t("лаунчер по умолчанию", "default launcher"), L10n.t("выбрать Apertura в системе", "set Apertura as default home")) {
        runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
    })
    systemTab.addView(sheet.metroRow(palette, appearance, L10n.t("настройки устройства", "device settings"), L10n.t("открыть системные настройки Android", "open Android system settings")) {
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    })

    systemTab.addView(sheet.metroSectionLabel(L10n.aboutSection, palette, appearance))
    val versionName = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "4.0"
    systemTab.addView(
        sheet.metroRow(palette, appearance, "Apertura v$versionName", L10n.aboutSubtitle) {}
    )
    systemTab.addView(
        sheet.metroRow(palette, appearance, L10n.telegramLabel, L10n.openLinkSub) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/qualbyyy"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    )
    systemTab.addView(
        sheet.metroRow(palette, appearance, L10n.githubLabel, L10n.openLinkSub) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/qualbyyy"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    )

    sheet.presentPivotHub(
        kicker = "APERTURA",
        categories = listOf(
            L10n.tabHome to homeTab,
            L10n.tabStyle to styleTab,
            L10n.tabWallpaper to wallpaperTab,
            L10n.tabWidgets to widgetsTab,
            L10n.tabAi to aiTab,
            L10n.tabSystem to systemTab
        ),
        initialTab = initialTab,
        palette = palette,
        appearance = appearance,
        animate = animate,
        initialScrollY = initialScrollY,
        onTabChanged = { tab -> currentActiveTab = tab }
    )
    sheet.setTopOnReveal {
        if (pendingHubRefresh) {
            pendingHubRefresh = false
            reopenAt(currentActiveTab)
        }
    }
}

