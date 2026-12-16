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
import android.widget.Toast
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
import kotlinx.coroutines.launch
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
        homeTab.addView(sheet.metroRow(palette, appearance, L10n.newWidget, "создать или сгенерировать через AI") {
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
        homeTab.addView(sheet.metroSectionLabel("свайп вниз на главном", palette, appearance).apply {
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

        homeTab.addView(sheet.metroSectionLabel("прокрутка виджетов", palette, appearance))
        val scrolls = ScrollDirection.entries
        homeTab.addView(
            sheet.metroOptionStrip(palette, appearance, scrolls.map { it.label.lowercase() }, scrolls.indexOf(appearance.scrollDirection)) { idx ->
                appearance = appearance.copy(scrollDirection = scrolls[idx])
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        )

        homeTab.addView(sheet.metroSectionLabel("выравнивание избранного", palette, appearance))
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
                resetValue = 25f
            ) { pct ->
                appearance = appearance.copy(homeSpacerHeightPct = pct.toInt().coerceIn(5, 45))
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        )
        homeTab.addView(spacerHeightWrap)

        homeTab.addView(sheet.metroSectionLabel(L10n.pinnedColsLabel, palette, appearance))
        val pinnedCols = listOf(1, 2)
        homeTab.addView(
            sheet.metroOptionStrip(
                palette,
                appearance,
                listOf("1 колонка", "2 колонки"),
                pinnedCols.indexOf(appearance.pinnedColumns).coerceAtLeast(0)
            ) { idx ->
                appearance = appearance.copy(pinnedColumns = pinnedCols[idx])
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        )

        val pinnedPkgs = store.getPinnedPackages()
        val pinnedResolved = pinnedPkgs.mapNotNull { pkg -> allApps.firstOrNull { it.packageName == pkg } }
        if (pinnedResolved.isNotEmpty()) {
            homeTab.addView(sheet.metroSectionLabel("порядок избранного", palette, appearance))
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
                                store.togglePin(app.packageName)
                                onWidgetsChanged()
                                reopenAt(0)
                            }
                        }
                    },
                    onReordered = { reordered ->
                        store.reorderPinned(reordered.map { it.packageName })
                        onWidgetsChanged()
                    }
                )
            )
        }

        val folders = store.getFolders()
        homeTab.addView(sheet.metroSectionLabel("папки на главном", palette, appearance))
        homeTab.addView(
            sheet.metroRow(palette, appearance, "+ создать папку", "сгруппировать закреплённые приложения") {
                showFolderEditorSheet(store, null, allApps, push = true) {
                    pendingHubRefresh = true
                    onWidgetsChanged()
                }
            }
        )
        folders.forEach { folder ->
            homeTab.addView(
                sheet.metroRow(palette, appearance, folder.name, "приложений: ${folder.packages.size}") {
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
                        val p = store.importFont(uri)
                        if (p != null) {
                            appearance = appearance.copy(fontProfile = FontProfile.CUSTOM, customFontPath = p)
                            store.saveAppearance(appearance)
                            onAppearanceChanged()
                            reopenAt(1)
                        } else {
                            Toast.makeText(context, "не удалось загрузить .ttf/.otf", Toast.LENGTH_SHORT).show()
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
            sheet.metroRow(palette, appearance, "загрузить свой шрифт", "форматы .ttf / .otf (например Lytkin)") {
                onPickFont { uri ->
                    val p = store.importFont(uri)
                    if (p != null) {
                        appearance = appearance.copy(fontProfile = FontProfile.CUSTOM, customFontPath = p)
                        store.saveAppearance(appearance)
                        onAppearanceChanged()
                        reopenAt(1)
                        Toast.makeText(context, "шрифт применён", Toast.LENGTH_SHORT).show()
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
            if (mgr.getIndexedCount(pack) > 0) return
            Toast.makeText(context, "загружаю индекс ${pack.label}...", Toast.LENGTH_SHORT).show()
            scope.launch(Dispatchers.Main) {
                mgr.syncOnlineIndex(pack).onSuccess { count ->
                    Toast.makeText(context, "✓ ${pack.label}: $count иконок", Toast.LENGTH_SHORT).show()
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
        val initialCount = iconManager?.getIndexedCount(appearance.appIconOnlinePack) ?: 0
        onlinePackWrap.addView(
            sheet.metroRow(
                palette,
                appearance,
                L10n.syncIconIndex,
                if (initialCount > 0) "в индексе: $initialCount приложений" else "скачать базу иконок из интернета"
            ) { subTv ->
                val mgr = iconManager ?: return@metroRow
                subTv?.text = "загружаю индекс ${appearance.appIconOnlinePack.label}..."
                scope.launch(Dispatchers.Main) {
                    mgr.syncOnlineIndex(appearance.appIconOnlinePack)
                        .onSuccess { count ->
                            subTv?.text = "✓ в индексе: $count приложений"
                            Haptics.confirm(styleTab)
                            onAppearanceChanged()
                        }
                        .onFailure { err ->
                            subTv?.text = "ошибка: ${err.message}"
                        }
                }
            }
        )
        iconDetailsWrap.addView(onlinePackWrap)
        styleTab.addView(iconDetailsWrap)

        // TAB 2: обои
        val wallpaperTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        wallpaperTab.addView(sheet.metroRow(palette, appearance, "выбрать фото из галереи", "установить собственное изображение фоном") {
            onPickPhoto { uri ->
                val path = store.importImage(uri, "wall")
                if (path != null) {
                    val cur = store.getWallpaperConfig()
                    store.saveWallpaperConfig(cur.copy(customImagePath = path))
                    onWallpaperChanged()
                    reopenAt(2)
                }
            }
        })
        wallpaperTab.addView(sheet.metroRow(palette, appearance, "системные обои", "использовать обои Android с параллаксом") {
            val cur = store.getWallpaperConfig()
            store.saveWallpaperConfig(cur.copy(customImagePath = ""))
            onWallpaperChanged()
            reopenAt(2)
        })

        val curScrim = store.getWallpaperConfig().scrimAlpha
        wallpaperTab.addView(sheet.metroSectionLabel("затемнение обоев", palette, appearance))
        wallpaperTab.addView(
            sheet.metroSlider(
                palette = palette,
                appearance = appearance,
                min = 0f,
                max = 0.85f,
                initial = curScrim,
                tickStep = 0.10f
            ) { alpha ->
                val cur = store.getWallpaperConfig()
                store.saveWallpaperConfig(cur.copy(scrimAlpha = alpha))
                if (onScrimChanged != null) {
                    onScrimChanged(alpha)
                } else {
                    onWallpaperChanged()
                }
            }
        )
        wallpaperTab.addView(
            sheet.metroToggleRow(palette, appearance, "размытие под меню", appearance.blurEnabled) { on ->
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
            widgetsTab.addView(sheet.metroSectionLabel("мини-виджеты (главный экран)", palette, appearance))
            addDraggableWidgetGroup(WidgetPlacement.MINI, miniList)
        }
        if (boardList.isNotEmpty()) {
            widgetsTab.addView(sheet.metroSectionLabel("экран виджетов", palette, appearance))
            addDraggableWidgetGroup(WidgetPlacement.BOARD, boardList)
        }
        if (fullList.isNotEmpty()) {
            widgetsTab.addView(sheet.metroSectionLabel("полноэкранные страницы", palette, appearance))
            addDraggableWidgetGroup(WidgetPlacement.FULLSCREEN, fullList)
        }

        widgetsTab.addView(sheet.metroSectionLabel("экран виджетов · сетка", palette, appearance))
        val colOpts = listOf(2, 3, 4, 6)
        widgetsTab.addView(
            sheet.metroOptionStrip(
                palette,
                appearance,
                colOpts.map { "$it кол." },
                colOpts.indexOf(appearance.boardColumns).coerceAtLeast(0)
            ) { idx ->
                appearance = appearance.copy(boardColumns = colOpts[idx])
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        )
        widgetsTab.addView(sheet.metroSectionLabel("высота карточек экрана виджетов", palette, appearance))
        widgetsTab.addView(
            sheet.metroSlider(
                palette = palette,
                appearance = appearance,
                min = 48f,
                max = 220f,
                initial = appearance.boardCardHeightDp.toFloat(),
                tickStep = 12f,
                valueFormatter = { "${it.toInt()} dp" },
                resetValue = 124f
            ) { h ->
                appearance = appearance.copy(boardCardHeightDp = h.toInt().coerceIn(48, 220))
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        )
        widgetsTab.addView(sheet.metroSectionLabel("отступы сетки экрана виджетов", palette, appearance))
        widgetsTab.addView(
            sheet.metroSlider(
                palette = palette,
                appearance = appearance,
                min = 0f,
                max = 16f,
                initial = appearance.boardGapDp.toFloat(),
                tickStep = 2f,
                valueFormatter = { "${it.toInt()} dp" },
                resetValue = 6f
            ) { gap ->
                appearance = appearance.copy(boardGapDp = gap.toInt().coerceIn(0, 16))
                store.saveAppearance(appearance)
                onAppearanceChanged()
            }
        )

        // TAB 4: ai
        val aiTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val currentAi = store.getAiConfig()
        var selectedAiIconPreset = currentAi.iconPreset
        var selectedAiCustomIconPath = currentAi.customIconPath
        val baseUrlInput = sheet.metroInput("https://openrouter.ai/api/v1", currentAi.baseUrl, palette, appearance)
        val apiKeyInput = sheet.metroInput("sk-... (шифруется в keystore)", currentAi.apiKey, palette, appearance, password = true)
        val modelInput = sheet.metroInput("openai/gpt-4o-mini", currentAi.model, palette, appearance)
        val sysPromptInput = sheet.metroInput("системный промпт", currentAi.systemPrompt, palette, appearance, multiline = true)

        val presets = listOf(
            Triple("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
            Triple("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
            Triple("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
            Triple("Ollama", "http://192.168.1.2:11434/v1", "llama3.2")
        )
        val initialPresetIdx = presets.indexOfFirst {
            currentAi.baseUrl.trim().trimEnd('/').equals(it.second, ignoreCase = true)
        }.coerceAtLeast(0)

        aiTab.addView(sheet.metroSectionLabel("провайдер ai", palette, appearance))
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
            iconLabelTv.text = "активная иконка: ${draftAi.resolvedIconPreset().label}"
        }

        aiTab.addView(sheet.metroSectionLabel("иконка ai", palette, appearance))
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
        aiTab.addView(
            sheet.metroOptionStrip(
                palette,
                appearance,
                iconPresets.map { it.label },
                iconPresets.indexOf(selectedAiIconPreset)
            ) { idx ->
                val chosen = iconPresets[idx]
                if (chosen == AiIconPreset.CUSTOM && selectedAiCustomIconPath.isBlank()) {
                    onPickPhoto { uri ->
                        val path = store.importImage(uri, "ai_icon")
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
                "загрузить свою иконку",
                if (selectedAiCustomIconPath.isNotBlank()) File(selectedAiCustomIconPath).name else "выбрать картинку из галереи"
            ) { subTv ->
                onPickPhoto { uri ->
                    val path = store.importImage(uri, "ai_icon")
                    if (path != null) {
                        selectedAiCustomIconPath = path
                        selectedAiIconPreset = AiIconPreset.CUSTOM
                        subTv?.text = File(path).name
                        store.saveAiConfig(
                            store.getAiConfig().copy(
                                iconPreset = selectedAiIconPreset,
                                customIconPath = selectedAiCustomIconPath
                            )
                        )
                        refreshAiIconPreview()
                        onWidgetsChanged()
                        Toast.makeText(context, "иконка AI обновлена", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
        aiTab.addView(sheet.metroSectionLabel("base url", palette, appearance))
        aiTab.addView(baseUrlInput)
        aiTab.addView(sheet.metroSectionLabel("api ключ", palette, appearance))
        aiTab.addView(apiKeyInput)
        aiTab.addView(sheet.metroSectionLabel("модель", palette, appearance))
        aiTab.addView(modelInput)
        val fetchModelsBtn = sheet.metroButton("выбрать из списка провайдера", palette, appearance, primary = false) {}
        fetchModelsBtn.setOnClickListener {
            Haptics.tick(it)
            val draftCfg = AiConfig(
                baseUrl = baseUrlInput.text.toString(),
                apiKey = apiKeyInput.text.toString(),
                model = modelInput.text.toString(),
                systemPrompt = sysPromptInput.text.toString()
            )
            fetchModelsBtn.isEnabled = false
            fetchModelsBtn.text = "загружаю модели..."
            scope.launch(Dispatchers.Main) {
                val res = aiClient.fetchModels(draftCfg)
                fetchModelsBtn.isEnabled = true
                fetchModelsBtn.text = "выбрать из списка провайдера"
                res.onSuccess { models ->
                    if (models.isEmpty()) {
                        Toast.makeText(context, "провайдер вернул пустой список моделей", Toast.LENGTH_SHORT).show()
                    } else {
                        showModelPickerSheet(store, models, modelInput.text.toString()) { chosen ->
                            modelInput.setText(chosen)
                            refreshAiIconPreview()
                        }
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "не удалось загрузить модели: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        aiTab.addView(fetchModelsBtn.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(Ds.TOUCH_MIN_DP)
            ).apply { bottomMargin = dp(8) }
        })
        aiTab.addView(sheet.metroSectionLabel("системный промпт", palette, appearance))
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
        val testBtn = sheet.metroButton("проверить", palette, appearance, primary = false) {}
        testBtn.setOnClickListener {
            Haptics.tick(it)
            val draftCfg = AiConfig(
                baseUrl = baseUrlInput.text.toString(),
                apiKey = apiKeyInput.text.toString(),
                model = modelInput.text.toString(),
                systemPrompt = sysPromptInput.text.toString()
            )
            testBtn.isEnabled = false
            testBtn.text = "проверка..."
            aiStatusView.visibility = View.VISIBLE
            aiStatusView.setTextColor(palette.sheetInkSecondary)
            aiStatusView.text = "отправляю тестовый запрос..."
            scope.launch(Dispatchers.Main) {
                val res = aiClient.testConnection(draftCfg)
                testBtn.isEnabled = true
                testBtn.text = "проверить"
                res.onSuccess { ms ->
                    aiStatusView.setTextColor(palette.accent)
                    aiStatusView.text = "подключение ок · ${ms} мс"
                }.onFailure { err ->
                    aiStatusView.setTextColor(palette.danger)
                    aiStatusView.text = "ошибка: ${err.message}"
                }
            }
        }
        val saveAiBtn = sheet.metroButton("сохранить", palette, appearance, primary = true) {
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
            Toast.makeText(context, "настройки ai сохранены", Toast.LENGTH_SHORT).show()
        }
        aiBtnRow.addView(testBtn.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f).apply { marginEnd = dp(10) }
        })
        aiBtnRow.addView(saveAiBtn.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f)
        })
        aiTab.addView(aiBtnRow)

        aiTab.addView(sheet.metroRow(palette, appearance, "очистить историю AI-чата", "начать диалог на AI-экране с чистого листа") {
            renderer.clearAiChatHistory()
            onWidgetsChanged()
            Toast.makeText(context, "история очищена", Toast.LENGTH_SHORT).show()
        })

        // TAB 5: система
        val systemTab = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        systemTab.addView(sheet.metroSectionLabel("список приложений и поиск", palette, appearance))
        systemTab.addView(
            sheet.metroToggleRow(palette, appearance, "клавиатура при открытии списка", appearance.autoOpenKeyboard) { on ->
                appearance = appearance.copy(autoOpenKeyboard = on)
                store.saveAppearance(appearance)
            }
        )
        systemTab.addView(
            sheet.metroToggleRow(palette, appearance, "автозапуск при 1 совпадении", appearance.autoLaunchSingle) { on ->
                appearance = appearance.copy(autoLaunchSingle = on)
                store.saveAppearance(appearance)
            }
        )
        systemTab.addView(
            sheet.metroToggleRow(palette, appearance, "калькулятор в строке поиска", appearance.searchCalculator) { on ->
                appearance = appearance.copy(searchCalculator = on)
                store.saveAppearance(appearance)
            }
        )
        val hiddenPkgs = store.getHiddenPackages()
        systemTab.addView(
            sheet.metroRow(
                palette,
                appearance,
                "скрытые приложения",
                if (hiddenPkgs.isEmpty()) "нет скрытых" else "скрыто: ${hiddenPkgs.size} · выбрать для возврата"
            ) {
                if (hiddenPkgs.isEmpty()) {
                    Toast.makeText(context, "скрытых приложений нет", Toast.LENGTH_SHORT).show()
                } else {
                    showHiddenAppsSheet(store, allApps, onChanged = {
                        pendingHubRefresh = true
                        onWidgetsChanged()
                    })
                }
            }
        )

        systemTab.addView(sheet.metroSectionLabel("уведомления и медиа", palette, appearance))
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
                    Toast.makeText(context, "разреши доступ к уведомлениям ниже", Toast.LENGTH_SHORT).show()
                }
            }
        )
        val notifGranted = AperturaNotificationService.isEnabled(context)
        systemTab.addView(
            sheet.metroRow(
                palette,
                appearance,
                "доступ к уведомлениям",
                if (notifGranted) "разрешён · работают точки и виджет музыки" else "выключен · нажми, чтобы включить"
            ) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            }
        )

        systemTab.addView(sheet.metroSectionLabel("тактильная вибрация", palette, appearance))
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

        systemTab.addView(sheet.metroSectionLabel("бэкап и сброс", palette, appearance))
        systemTab.addView(sheet.metroRow(palette, appearance, "экспорт настроек и виджетов (.json)", "api-ключ не включается ради безопасности") {
            onExportBackup()
        })
        systemTab.addView(sheet.metroRow(palette, appearance, "импорт из бэкапа (.json)", "восстановить стиль, приложения и виджеты") {
            onImportBackup()
        })

        var armedReset = false
        systemTab.addView(
            sheet.metroRow(palette, appearance, "сбросить виджеты к стандартным", "вернёт исходный набор мини и полноэкранных виджетов", isDanger = true) { subTv ->
                if (!armedReset) {
                    armedReset = true
                    subTv?.text = "нажми ещё раз в течение 3 сек для подтверждения"
                    subTv?.postDelayed({
                        armedReset = false
                        subTv.text = "вернёт исходный набор мини и полноэкранных виджетов"
                    }, 3000L)
                } else {
                    armedReset = false
                    store.resetDefaultWidgets()
                    onWidgetsChanged()
                    Toast.makeText(context, "виджеты сброшены", Toast.LENGTH_SHORT).show()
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

        systemTab.addView(sheet.metroSectionLabel("система Android", palette, appearance))
        systemTab.addView(sheet.metroRow(palette, appearance, "стартовая настройка", "пройти мастер запуска заново") {
            dismiss()
            onRelaunchOnboarding()
        })
        systemTab.addView(sheet.metroRow(palette, appearance, "лаунчер по умолчанию", "выбрать Apertura в системе") {
            runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        })
        systemTab.addView(sheet.metroRow(palette, appearance, "настройки устройства", "открыть системные настройки Android") {
            runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        })

        systemTab.addView(sheet.metroSectionLabel(L10n.aboutSection, palette, appearance))
        systemTab.addView(
            sheet.metroRow(palette, appearance, "Apertura v1", L10n.aboutSubtitle) {}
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
        val searchInput = sheet.metroInput("поиск модели (${models.size})...", "", palette, appearance)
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
                val sub = if (modelId.equals(currentModel.trim(), ignoreCase = true)) "выбрана сейчас" else null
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
                renderList(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        sheet.presentFull(
            kicker = "МОДЕЛИ AI",
            palette = palette,
            appearance = appearance,
            headerView = sheet.metroHeader("выбор модели", palette, appearance),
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
        val searchInput = sheet.metroInput("поиск виджета (${providers.size})...", "", palette, appearance)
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
                renderList(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        sheet.presentFull(
            kicker = "ВИДЖЕТЫ ANDROID",
            palette = palette,
            appearance = appearance,
            headerView = sheet.metroHeader("выбор виджета", palette, appearance),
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

        hiddenSet.forEach { pkg ->
            val label = allApps.firstOrNull { it.packageName == pkg }?.label ?: pkg
            box.addView(sheet.metroRow(palette, appearance, label, "вернуть в список") {
                store.toggleHidden(pkg)
                onChanged()
                sheet.popOrDismiss()
            })
        }

        sheet.presentPanel(
            kicker = "СИСТЕМА",
            title = "скрытые приложения",
            palette = palette,
            appearance = appearance,
            content = box,
            footerActions = listOf("показать все" to {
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
        val resolved = folder.packages.mapNotNull { key ->
            allApps.firstOrNull { it.key == key || it.packageName == key }
        }
        val cols = folder.columns.coerceIn(1, 3)
        val iconTint = if (appearance.appIconUseAccent) palette.accent else palette.sheetInk

        if (resolved.isEmpty()) {
            box.addView(TextView(context).apply {
                text = L10n.folderEmpty
                Ds.applyBody(this, appearance, palette.sheetInkMuted, 14f)
                setPadding(0, dp(8), 0, dp(8))
            })
        } else {
            addFolderAppGrid(box, resolved, cols, appearance, palette, iconManager, scope, iconTint, onLaunchApp, onLongClickApp)
        }

        sheet.presentPanel(
            kicker = L10n.folderKicker,
            title = folder.name,
            palette = palette,
            appearance = appearance,
            content = box,
            footerActions = listOf(
                L10n.configure to {
                    showFolderEditorSheet(store, folder, allApps, push = true) {
                        onChanged()
                    }
                }
            )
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
        onEditWidget: () -> Unit
    ) {
        val appearance = store.getAppearance()
        val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val keys = item.body.split(",").map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { store.getPinnedPackages() }
        val aliases = store.getAppAliases()
        val cached = store.getPinnedLabelCache()
        val shortcuts = store.getPinnedShortcuts()
        val pm = context.packageManager
        val cols = item.folderColumns.coerceIn(1, 3)
        val iconTint = if (appearance.appIconUseAccent) palette.accent else palette.sheetInk

        val resolvedList = keys.map { rawKey ->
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

        if (resolvedList.isEmpty()) {
            box.addView(TextView(context).apply {
                text = L10n.folderEmpty
                Ds.applyBody(this, appearance, palette.sheetInkMuted, 14f)
                setPadding(0, dp(8), 0, dp(8))
            })
        } else {
            addFolderAppGrid(box, resolvedList, cols, appearance, palette, iconManager, scope, iconTint, onLaunchApp, onLongClickApp)
        }

        sheet.presentPanel(
            kicker = "${L10n.folderKicker} · ${resolvedList.size}",
            title = item.title.ifBlank { "папка" },
            palette = palette,
            appearance = appearance,
            content = box,
            footerActions = listOf(
                L10n.configure to {
                    onEditWidget()
                }
            )
        )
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
                        dismiss()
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
                            dismiss()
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
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(Ds.SPACE_LG), dp(4), dp(Ds.SPACE_LG), dp(16))
        }
        val nameInput = sheet.metroInput("название папки", existing?.name ?: "", palette, appearance)
        val searchInput = sheet.metroInput("поиск приложений...", "", palette, appearance)
        root.addView(sheet.metroSectionLabel("название", palette, appearance))
        root.addView(nameInput)
        var selectedFolderCols = (existing?.columns ?: 1).coerceIn(1, 3)
        val fColOpts = listOf(1, 2, 3)
        root.addView(sheet.metroSectionLabel("колонки в папке", palette, appearance))
        root.addView(
            sheet.metroOptionStrip(
                palette,
                appearance,
                listOf("1 кол.", "2 кол.", "3 кол."),
                fColOpts.indexOf(selectedFolderCols).coerceAtLeast(0)
            ) { idx -> selectedFolderCols = fColOpts[idx] }
        )
        root.addView(sheet.metroSectionLabel("приложения в папке", palette, appearance))
        root.addView(searchInput)

        val selectedPkgs = (existing?.packages ?: emptyList()).toMutableSet()
        val listScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listCol)
        root.addView(listScroll)

        fun renderApps(query: String) {
            listCol.removeAllViews()
            val q = query.trim()
            val filtered = if (q.isEmpty()) {
                allApps.sortedByDescending { it.packageName in selectedPkgs }
            } else {
                allApps.filter { SmartSearch.matchesApp(it.label, q) }
            }
            filtered.forEach { app ->
                val chosen = app.packageName in selectedPkgs
                val rawLabel = if (chosen) "✓  ${app.label}" else app.label
                listCol.addView(
                    sheet.metroRow(
                        palette,
                        appearance,
                        rawLabel,
                        if (chosen) "в папке" else null
                    ) {
                        if (app.packageName in selectedPkgs) selectedPkgs.remove(app.packageName)
                        else selectedPkgs.add(app.packageName)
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
                renderApps(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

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
                    name = nameInput.text.toString().trim().ifBlank { "Папка" },
                    packages = selectedPkgs.toList(),
                    columns = selectedFolderCols
                )
                store.upsertFolder(folder)
                onSaved()
                sheet.popOrDismiss()
            })
        }

        sheet.presentFull(
            kicker = "ПАПКА",
            palette = palette,
            appearance = appearance,
            headerView = sheet.metroHeader(if (existing == null) "новая папка" else existing.name, palette, appearance),
            bodyView = root,
            footerActions = actions,
            push = push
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
        val input = sheet.metroInput("текст заметки...", item.body, palette, appearance, multiline = true)
        box.addView(input)

        sheet.presentPanel(
            kicker = "ЗАМЕТКА",
            title = item.title.lowercase(Locale("ru")),
            palette = palette,
            appearance = appearance,
            content = box,
            footerActions = listOf(
                "сохранить" to {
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
                        Toast.makeText(context, "иконка обновлена", Toast.LENGTH_SHORT).show()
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
                if (app.shortcutId.isNotBlank()) "удалить ярлык" else L10n.uninstallApp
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
        var selectedWeatherCity = existing?.weatherCity ?: ""
        var selectedWeatherLat = existing?.weatherLat ?: Double.NaN
        var selectedWeatherLon = existing?.weatherLon ?: Double.NaN
        var selectedWeatherUseLoc = existing?.weatherUseLocation ?: false
        val selectedAppGridPkgs = (existing?.takeIf { it.kind == WidgetKind.APP_GRID }?.body ?: "")
            .split(",").map { it.trim() }.filter { it.isNotBlank() }.toMutableSet()
        var activeAiJob: Job? = null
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

        val titleInput = sheet.metroInput("название виджета", existing?.title ?: "", palette, appearance)
        val bodyInput = sheet.metroInput(
            "текст или минуты",
            if (existing?.kind == WidgetKind.TIMER) existing.subtitle else existing?.body ?: "",
            palette,
            appearance
        )
        val captionInput = sheet.metroInput("подпись на фото (необязательно)", existing?.body ?: "", palette, appearance)
        val codeInput = sheet.metroInput(
            "html/css/js (используй var(--drd-*))",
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
                subtitle = if (selectedKind == WidgetKind.TIMER) bodyInput.text.toString().trim().ifBlank { "25" } else "",
                body = rawBody,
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
        spanSection.addView(sheet.metroSectionLabel("ширина в сетке (1–4)", palette, appearance))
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
        spanSection.addView(sheet.metroSectionLabel("высота в сетке (1–4)", palette, appearance))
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
            WidgetPlacement.FULLSCREEN to "полноэкранный",
            WidgetPlacement.MINI to "главная (мини)",
            WidgetPlacement.BOARD to "экран виджетов"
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
        layoutSection.addView(sheet.metroSectionLabel("положение", palette, appearance))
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
        layoutSection.addView(sheet.metroSectionLabel("масштаб", palette, appearance))
        layoutSection.addView(
            sheet.metroSlider(
                palette = palette,
                appearance = appearance,
                min = 0.50f,
                max = 2.20f,
                initial = selectedScale,
                tickStep = 0.10f,
                resetValue = 1.0f
            ) { nextScale ->
                selectedScale = nextScale
                refreshPreview()
            }
        )

        fun tapAppDisplayLabel(pkg: String): String {
            if (pkg.isBlank()) return "по умолчанию"
            return installedApps.firstOrNull { it.packageName == pkg }?.label ?: pkg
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
                text = "действие по тапу"
                Ds.applyTitle(this, appearance, palette.sheetInk, 22f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            topRow.addView(TextView(context).apply {
                text = "← назад"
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

            val searchBox = sheet.metroInput("поиск приложения...", "", palette, appearance)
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
                    listCol.addView(sheet.metroRow(palette, appearance, "по умолчанию", "стандартное действие виджета") {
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
                        selectedTapAppPackage = app.packageName
                        tapActionSubTv?.text = tapAppDisplayLabel(app.packageName)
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
            "действие по тапу",
            tapAppDisplayLabel(selectedTapAppPackage)
        ) { subTv ->
            tapActionSubTv = subTv
            showInlineTapAppPicker()
        }
        tapActionSection.addView(tapActionRow)

        val mediaSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        mediaSection.addView(
            sheet.metroToggleRow(palette, appearance, "показывать обложку трека", selectedShowCover) { on ->
                selectedShowCover = on
                refreshPreview()
            }
        )

        val bodySection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val bodyLabel = sheet.metroSectionLabel("текст", palette, appearance)
        bodySection.addView(bodyLabel)
        bodySection.addView(bodyInput)

        val photoSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val photoRow = sheet.metroRow(
            palette,
            appearance,
            "выбрать фото из галереи",
            if (selectedImagePath.isNotBlank()) File(selectedImagePath).name else "файл не выбран"
        ) { subTv ->
            onPickPhoto { uri ->
                val saved = store.importImage(uri, "widget")
                if (saved != null) {
                    selectedImagePath = saved
                    subTv?.text = File(saved).name
                    refreshPreview()
                }
            }
        }
        photoSection.addView(sheet.metroSectionLabel("фотография", palette, appearance))
        photoSection.addView(photoRow)
        photoSection.addView(captionInput)

        val sysWidgetSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val sysWidgetRow = sheet.metroRow(
            palette,
            appearance,
            "выбрать системный виджет",
            if (selectedAppWidgetId >= 0) "привязан (id #$selectedAppWidgetId)" else "любой виджет из приложений Android"
        ) { subTv ->
            onPickSystemWidget?.invoke { newId, label ->
                if (selectedAppWidgetId >= 0 && selectedAppWidgetId != newId) {
                    onDeleteSystemWidget?.invoke(selectedAppWidgetId)
                }
                selectedAppWidgetId = newId
                subTv?.text = "$label (#$newId)"
                if (titleInput.text.isNullOrBlank()) titleInput.setText(label)
                refreshPreview()
            }
        }
        sysWidgetSection.addView(sheet.metroSectionLabel("системный виджет Android", palette, appearance))
        sysWidgetSection.addView(sysWidgetRow)

        val appGridSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val appGridRow = sheet.metroRow(
            palette,
            appearance,
            "выбрать приложения для виджета",
            if (selectedAppGridPkgs.isEmpty()) "по умолчанию: закреплённые" else "выбрано: ${selectedAppGridPkgs.size}"
        ) { subTv ->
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
            fun closeGridPicker(): Boolean {
                studioRoot.removeView(pickerOverlay)
                sheet.setTopBackInterceptor(null)
                subTv?.text = if (selectedAppGridPkgs.isEmpty()) "по умолчанию: закреплённые" else "выбрано: ${selectedAppGridPkgs.size}"
                refreshPreview()
                return true
            }
            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(TextView(context).apply {
                text = "приложения виджета"
                Ds.applyTitle(this, appearance, palette.sheetInk, 22f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            topRow.addView(TextView(context).apply {
                text = L10n.done
                Ds.applyLabel(this, appearance, palette.accent)
                minimumHeight = dp(Ds.TOUCH_MIN_DP)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), 0, 0, 0)
                setOnClickListener { Haptics.tick(it); closeGridPicker() }
            })
            pickerOverlay.addView(topRow)
            val sBox = sheet.metroInput("поиск приложений...", "", palette, appearance)
            pickerOverlay.addView(sBox)
            val lScroll = ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            val lCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            lScroll.addView(lCol)
            pickerOverlay.addView(lScroll)

            fun renderGridApps(q: String) {
                lCol.removeAllViews()
                val trim = q.trim()
                val filtered = if (trim.isEmpty()) {
                    installedApps.sortedByDescending { it.key in selectedAppGridPkgs || it.packageName in selectedAppGridPkgs }
                } else {
                    installedApps.filter { SmartSearch.matchesApp(it.label, trim) }
                }
                filtered.forEach { app ->
                    val chosen = app.key in selectedAppGridPkgs || (app.userSerial == 0L && app.packageName in selectedAppGridPkgs)
                    val rawLbl = if (chosen) "✓  ${app.label}" else app.label
                    lCol.addView(sheet.metroRow(palette, appearance, rawLbl) {
                        if (chosen) {
                            selectedAppGridPkgs.remove(app.key)
                            if (app.userSerial == 0L) selectedAppGridPkgs.remove(app.packageName)
                        } else {
                            selectedAppGridPkgs.add(app.key)
                        }
                        renderGridApps(sBox.text.toString())
                    }.also { row ->
                        if (app.isWorkProfile) {
                            (row.getChildAt(0) as? TextView)?.text = Ds.withWorkBadge(context, rawLbl, palette.sheetInk)
                        }
                    })
                }
            }
            renderGridApps("")
            sBox.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderGridApps(s?.toString() ?: "") }
                override fun afterTextChanged(s: Editable?) {}
            })
            studioRoot.addView(pickerOverlay)
            sheet.setTopBackInterceptor { closeGridPicker() }
        }
        appGridSection.addView(sheet.metroSectionLabel("список приложений", palette, appearance))
        appGridSection.addView(appGridRow)
        val gridColOpts = listOf(1, 2, 3)
        appGridSection.addView(sheet.metroSectionLabel("колонки в папке", palette, appearance))
        appGridSection.addView(
            sheet.metroOptionStrip(
                palette,
                appearance,
                listOf("1 кол.", "2 кол.", "3 кол."),
                gridColOpts.indexOf(selectedFolderCols).coerceAtLeast(0)
            ) { idx ->
                selectedFolderCols = gridColOpts[idx]
                refreshPreview()
            }
        )
        val previewModes = FolderPreviewMode.entries
        appGridSection.addView(sheet.metroSectionLabel("вид карточки папки", palette, appearance))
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
            sheet.metroToggleRow(palette, appearance, "разворачивать по тапу", selectedFolderExpandable) { on ->
                selectedFolderExpandable = on
                refreshPreview()
            }
        )

        // Battery fill side selector (LEFT / RIGHT / TOP / BOTTOM)
        val batterySection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val batterySides = BatteryFillSide.entries
        batterySection.addView(sheet.metroSectionLabel("сторона шкалы батареи", palette, appearance))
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
        weatherSection.addView(sheet.metroSectionLabel("погода (Open-Meteo)", palette, appearance))
        val weatherCityInput = sheet.metroInput("введи город (например: Москва)", selectedWeatherCity, palette, appearance)
        val weatherSearchResults = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val weatherSearchBtn = sheet.metroButton("найти город", palette, appearance, primary = false) {
            val q = weatherCityInput.text.toString().trim()
            val repo = weatherRepo
            if (q.length < 2 || repo == null) {
                Toast.makeText(context, "введи минимум 2 буквы города", Toast.LENGTH_SHORT).show()
                return@metroButton
            }
            weatherSearchResults.removeAllViews()
            weatherSearchResults.addView(TextView(context).apply {
                text = "ищу город..."
                Ds.applyBody(this, appearance, palette.sheetInkMuted, 13f)
                setPadding(0, dp(4), 0, dp(6))
            })
            scope.launch(Dispatchers.Main) {
                repo.searchCities(q).onSuccess { cities ->
                    weatherSearchResults.removeAllViews()
                    if (cities.isEmpty()) {
                        weatherSearchResults.addView(TextView(context).apply {
                            text = "ничего не найдено"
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
                    Toast.makeText(context, L10n.aiNoNetwork, Toast.LENGTH_SHORT).show()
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
        weatherSection.addView(
            sheet.metroToggleRow(palette, appearance, "определять по геолокации", selectedWeatherUseLoc) { on ->
                if (on && onRequestLocation != null) {
                    onRequestLocation { granted ->
                        selectedWeatherUseLoc = granted
                        if (!granted) Toast.makeText(context, "нет доступа к геолокации", Toast.LENGTH_SHORT).show()
                        refreshPreview()
                    }
                } else {
                    selectedWeatherUseLoc = on
                    refreshPreview()
                }
            }
        )

        val codeSection = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val aiPromptInput = sheet.metroInput("опиши новый виджет с нуля (в стиле Apertura)", "", palette, appearance)
        val refineInput = sheet.metroInput("изменить текущий виджет (например: убери текст / увеличь кнопку)", "", palette, appearance)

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
                Toast.makeText(context, "опиши идею виджета", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(context, L10n.aiWidgetReady, Toast.LENGTH_SHORT).show()
                    refreshPreview()
                }.onFailure { err ->
                    val msg = err.message ?: L10n.aiNoNetwork
                    showAiStatus(msg, isError = true)
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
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
                    Toast.makeText(context, L10n.aiWidgetRefined, Toast.LENGTH_SHORT).show()
                    refreshPreview()
                }.onFailure { err ->
                    val msg = err.message ?: L10n.aiNoNetwork
                    showAiStatus(msg, isError = true)
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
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
        codeSection.addView(sheet.metroSectionLabel("шаблоны", palette, appearance))
        codeSection.addView(
            sheet.metroOptionStrip(palette, appearance, WidgetTemplates.ALL.map { it.first.lowercase() }, 0) { idx ->
                val (tplName, tplHtml) = WidgetTemplates.ALL[idx]
                codeInput.setText(tplHtml)
                if (titleInput.text.isNullOrBlank()) titleInput.setText(tplName)
                refineInput.visibility = View.VISIBLE
                refineAiBtn.visibility = View.VISIBLE
                refreshPreview()
            }
        )
        codeSection.addView(sheet.metroSectionLabel("генерация и доработка AI", palette, appearance))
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
        codeSection.addView(sheet.metroSectionLabel("код (html/css/js)", palette, appearance))

        val htmlFileRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        htmlFileRow.addView(
            sheet.metroButton("импорт .html", palette, appearance, primary = false) {
                onPickTextFile { uri ->
                    val text = store.readTextFromUri(uri)
                    if (text != null && text.isNotBlank()) {
                        codeInput.setText(text)
                        if (titleInput.text.isNullOrBlank()) titleInput.setText("HTML-виджет")
                        refineInput.visibility = View.VISIBLE
                        refineAiBtn.visibility = View.VISIBLE
                        refreshPreview()
                        Toast.makeText(context, "файл загружен", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "не удалось прочитать .html", Toast.LENGTH_SHORT).show()
                    }
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f).apply { marginEnd = dp(10) }
            }
        )
        htmlFileRow.addView(
            sheet.metroButton("экспорт .html", palette, appearance, primary = false) {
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
        val nativeAiInput = sheet.metroInput("изменить этот виджет через AI (переведёт в HTML)", "", palette, appearance)
        val nativeAiBtn = sheet.metroButton("изменить через AI", palette, appearance, primary = false) {}
        nativeAiSection.addView(sheet.metroSectionLabel("доработка через AI", palette, appearance))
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
            bodyLabel.text = if (selectedKind == WidgetKind.TIMER) "МИНУТЫ" else "ТЕКСТ ЗАМЕТКИ"
            photoSection.visibility = if (selectedKind == WidgetKind.PHOTO) View.VISIBLE else View.GONE
            sysWidgetSection.visibility = if (selectedKind == WidgetKind.SYSTEM_WIDGET) View.VISIBLE else View.GONE
            appGridSection.visibility = if (selectedKind == WidgetKind.APP_GRID) View.VISIBLE else View.GONE
            codeSection.visibility = if (selectedKind == WidgetKind.HTML_CUSTOM) View.VISIBLE else View.GONE
            refreshPreview()
        }

        val kinds = WidgetKind.entries
        val kindSeg = sheet.metroOptionStrip(
            palette,
            appearance,
            kinds.map { L10n.kindLabel(it) },
            kinds.indexOf(selectedKind)
        ) { idx ->
            selectedKind = kinds[idx]
            syncKindVisibility()
        }

        nativeAiBtn.setOnClickListener {
            val tweak = nativeAiInput.text.toString().trim()
            if (tweak.isEmpty()) {
                Toast.makeText(context, "опиши что изменить через AI", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Haptics.tick(it)
            nativeAiInput.setText("")
            nativeAiBtn.text = "генерирую..."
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
                nativeAiBtn.text = "изменить через AI"
                nativeAiBtn.isEnabled = true
                res.onSuccess { html ->
                    selectedKind = WidgetKind.HTML_CUSTOM
                    codeInput.setText(html)
                    refineInput.visibility = View.VISIBLE
                    refineAiBtn.visibility = View.VISIBLE
                    Haptics.confirm(studioRoot)
                    showAiStatus(L10n.aiWidgetReady)
                    Toast.makeText(context, L10n.aiWidgetReady, Toast.LENGTH_SHORT).show()
                    syncKindVisibility()
                }.onFailure { err ->
                    val msg = err.message ?: L10n.aiNoNetwork
                    showAiStatus(msg, isError = true)
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }
        }

        box.addView(sheet.metroSectionLabel("превью", palette, appearance))
        box.addView(previewFrame)
        box.addView(aiStatusBanner)
        box.addView(sheet.metroSectionLabel("название", palette, appearance))
        box.addView(titleInput)
        box.addView(sheet.metroSectionLabel("размещение", palette, appearance))
        box.addView(placementSeg)
        box.addView(spanSection)
        box.addView(sheet.metroSectionLabel("тип", palette, appearance))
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

        fun cleanupStudio() {
            studioClosed = true
            activeAiJob?.cancel()
            renderer.destroyWebViews(previewFrame)
        }
        previewFrame.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { cleanupStudio() }
        })

        var armedDelete = false
        val actions = buildList<Pair<String, () -> Unit>> {
            if (existing != null) {
                add(L10n.delete to {
                    if (!armedDelete) {
                        armedDelete = true
                        Toast.makeText(context, "нажми ещё раз для подтверждения", Toast.LENGTH_SHORT).show()
                        scroll.postDelayed({ armedDelete = false }, 3000L)
                    } else {
                        cleanupStudio()
                        if (existing.appWidgetId >= 0) {
                            onDeleteSystemWidget?.invoke(existing.appWidgetId)
                        }
                        store.deleteWidget(existing.id)
                        onSaved()
                        sheet.popOrDismiss()
                    }
                    Unit
                })
                add(L10n.duplicate to {
                    cleanupStudio()
                    val draft = buildDraftItem()
                    val copy = draft.copy(
                        id = java.util.UUID.randomUUID().toString().take(8),
                        title = "${draft.title} (копия)"
                    )
                    store.upsertWidget(copy)
                    onSaved()
                    sheet.popOrDismiss()
                })
            }
            add(L10n.save to {
                cleanupStudio()
                val item = buildDraftItem()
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
            onCancel = { cleanupStudio() }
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

        sheet.presentPanel(
            kicker = "ВИДЖЕТ",
            title = title,
            palette = palette,
            appearance = appearance,
            content = box,
            footerActions = listOf(
                "отмена" to {
                    dismiss()
                    onResult(null)
                },
                "готово" to {
                    val value = input.text.toString()
                    dismiss()
                    onResult(value)
                }
            ),
            onCancel = { onResult(null) }
        )
    }
}
