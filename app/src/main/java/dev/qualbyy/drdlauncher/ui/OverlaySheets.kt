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

/**
 * Unified Typographic Metro overlays:
 * - 6-category swipeable Metro Pivot Settings Hub (главная, стиль, обои, виджеты, ai, система)
 * - Metro Widget Studio (live preview, 5 templates, AI generate + refine, .html import/export)
 * - App Action Panel (with App Shortcuts), Quick Note Panel, Hidden Apps Panel & JS Prompt Panel
 */
class OverlaySheetHost(
    private val context: Context,
    private val sheet: SheetSurface
) {
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()

    val isOpen: Boolean get() = sheet.isOpen
    fun dismiss() = sheet.dismiss()
    fun handleBack(): Boolean = sheet.handleBack()

    private var refreshNotifStatusAction: (() -> Unit)? = null
    fun onHostResume() {
        refreshNotifStatusAction?.invoke()
    }

    fun showSettingsHub(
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

    private fun showModelPickerSheet(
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

    fun showSystemWidgetPickerSheet(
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

    private fun showHiddenAppsSheet(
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

    fun showFolderSheet(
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

    private fun showAppsReorderSheet(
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

    fun showAppGridSheet(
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

    private fun addFolderAppGrid(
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

    fun showFolderEditorSheet(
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
    fun showAppMultiPickerSheet(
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

    fun showQuickNoteSheet(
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

    fun showAppActionSheet(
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

    fun showWidgetStudio(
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
            val showBody = selectedKind == WidgetKind.NOTE || selectedKind == WidgetKind.TIMER
            val showLayout = selectedKind in setOf(
                WidgetKind.CLOCK, WidgetKind.BATTERY, WidgetKind.NOTE, WidgetKind.TIMER, WidgetKind.MEDIA, WidgetKind.APP_GRID, WidgetKind.WEATHER, WidgetKind.GOOGLE_SEARCH
            )
            layoutSection.visibility = if (showLayout) View.VISIBLE else View.GONE
            tapActionSection.visibility = if (selectedKind == WidgetKind.SYSTEM_WIDGET || selectedKind == WidgetKind.APP_GRID) View.GONE else View.VISIBLE
            nativeAiSection.visibility = if (selectedKind == WidgetKind.HTML_CUSTOM || selectedKind == WidgetKind.SYSTEM_WIDGET) View.GONE else View.VISIBLE
            mediaSection.visibility = if (selectedKind == WidgetKind.MEDIA) View.VISIBLE else View.GONE
            batterySection.visibility = if (selectedKind == WidgetKind.BATTERY) View.VISIBLE else View.GONE
            weatherSection.visibility = if (selectedKind == WidgetKind.WEATHER) View.VISIBLE else View.GONE
            bodySection.visibility = if (showBody) View.VISIBLE else View.GONE
            bodyLabel.text = if (selectedKind == WidgetKind.TIMER) L10n.t("МИНУТЫ", "MINUTES") else L10n.t("ТЕКСТ ЗАМЕТКИ", "NOTE TEXT")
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
            add(L10n.save to {
                studioCommitted = true
                val item = buildDraftItem()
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

    fun showJsPromptSheet(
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

    private fun buildFolderIconPicker(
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

    /** Visual 1x1..4x4 widget size selector with live proportional preview. */
    fun showWidgetSizePickerSheet(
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
}
