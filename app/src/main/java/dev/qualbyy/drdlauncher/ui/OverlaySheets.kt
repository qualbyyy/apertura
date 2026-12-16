package dev.qualbyy.drdlauncher.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.net.Uri
import dev.qualbyy.drdlauncher.data.AiClient
import dev.qualbyy.drdlauncher.data.AppEntry
import dev.qualbyy.drdlauncher.data.AppFolder
import dev.qualbyy.drdlauncher.data.AppShortcutItem
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.WeatherRepository
import dev.qualbyy.drdlauncher.data.WidgetItem
import dev.qualbyy.drdlauncher.data.WidgetPlacement
import dev.qualbyy.drdlauncher.widget.WidgetRenderer
import kotlinx.coroutines.CoroutineScope

/**
 * Facade for Apertura's Typographic Metro overlay sheets.
 * Implementations are split across:
 * - SettingsHubSheet.kt
 * - WidgetStudioSheet.kt
 * - FolderAndGridSheets.kt
 * - AppActionAndPickerSheets.kt
 */
class OverlaySheetHost(
    internal val context: Context,
    internal val sheet: SheetSurface
) {
    private val density = context.resources.displayMetrics.density
    internal fun dp(v: Int): Int = (v * density).toInt()

    val isOpen: Boolean get() = sheet.isOpen
    fun dismiss() = sheet.dismiss()
    fun handleBack(): Boolean = sheet.handleBack()

    internal var refreshNotifStatusAction: (() -> Unit)? = null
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
    ) = presentSettingsHub(
        store, aiClient, scope, renderer, allApps, iconManager, weatherRepo, onRequestLocation,
        onPickPhoto, onPickFont, onPickTextFile, onPickSystemWidget, onDeleteSystemWidget,
        onExportHtml, onExportBackup, onImportBackup, onModeChanged, onWallpaperChanged,
        onScrimChanged, onAppearanceChanged, onWidgetsChanged, onRelaunchOnboarding,
        initialTab, initialScrollY, animate
    )

    fun showSystemWidgetPickerSheet(
        store: LauncherStore,
        providers: List<Pair<String, AppWidgetProviderInfo>>,
        onProviderChosen: (AppWidgetProviderInfo, String) -> Unit
    ) = presentSystemWidgetPickerSheet(store, providers, onProviderChosen)

    fun showFolderSheet(
        store: LauncherStore,
        folder: AppFolder,
        allApps: List<AppEntry>,
        iconManager: AppIconManager? = null,
        scope: CoroutineScope? = null,
        onLaunchApp: (AppEntry) -> Unit,
        onLongClickApp: ((AppEntry) -> Unit)? = null,
        onChanged: () -> Unit
    ) = presentFolderSheet(store, folder, allApps, iconManager, scope, onLaunchApp, onLongClickApp, onChanged)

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
    ) = presentAppGridSheet(store, item, allApps, iconManager, scope, onLaunchApp, onLongClickApp, onEditWidget, onChanged)

    fun showFolderEditorSheet(
        store: LauncherStore,
        existing: AppFolder?,
        allApps: List<AppEntry>,
        push: Boolean = false,
        onSaved: () -> Unit
    ) = presentFolderEditorSheet(store, existing, allApps, push, onSaved)

    fun showQuickNoteSheet(
        store: LauncherStore,
        item: WidgetItem,
        onSaved: () -> Unit
    ) = presentQuickNoteSheet(store, item, onSaved)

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
    ) = presentAppActionSheet(
        store, app, isPinned, currentAlias, shortcuts, canUninstall,
        onLaunchShortcut, onPickCustomIcon, onUninstall, onStartDragReorder, onAppDetails, onChanged
    )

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
    ) = presentWidgetStudio(
        store, aiClient, scope, renderer, installedApps, existing, weatherRepo, onRequestLocation,
        onPickPhoto, onPickTextFile, onExportHtml, onSaved, defaultPlacement, push,
        onPickSystemWidget, onDeleteSystemWidget
    )

    fun showJsPromptSheet(
        store: LauncherStore,
        title: String,
        defaultValue: String,
        onResult: (String?) -> Unit
    ) = presentJsPromptSheet(store, title, defaultValue, onResult)

    fun showWidgetSizePickerSheet(
        store: LauncherStore,
        renderer: WidgetRenderer,
        item: WidgetItem,
        onDismiss: () -> Unit = {},
        onApply: (cols: Int, rows: Int) -> Unit
    ) = presentWidgetSizePickerSheet(store, renderer, item, onDismiss, onApply)
}
