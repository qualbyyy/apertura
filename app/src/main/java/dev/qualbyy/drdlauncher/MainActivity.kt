package dev.qualbyy.drdlauncher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.WallpaperManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import dev.qualbyy.drdlauncher.data.AiClient
import dev.qualbyy.drdlauncher.data.AperturaNotificationService
import dev.qualbyy.drdlauncher.data.AppEntry
import dev.qualbyy.drdlauncher.data.AppRepository
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.DoubleTapAction
import dev.qualbyy.drdlauncher.data.HomeAlignment
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.NotificationBadgeStyle
import dev.qualbyy.drdlauncher.data.PinnedShortcutEntry
import dev.qualbyy.drdlauncher.data.ScrollDirection
import dev.qualbyy.drdlauncher.data.SmartSearch
import dev.qualbyy.drdlauncher.data.SurfaceStyle
import dev.qualbyy.drdlauncher.data.SwipeDownAction
import dev.qualbyy.drdlauncher.data.WeatherRepository
import dev.qualbyy.drdlauncher.data.WidgetItem
import dev.qualbyy.drdlauncher.data.WidgetKind
import dev.qualbyy.drdlauncher.data.WidgetPlacement
import dev.qualbyy.drdlauncher.data.WidgetSpan
import dev.qualbyy.drdlauncher.ui.AlphabetScrubberView
import dev.qualbyy.drdlauncher.ui.AppIconManager
import dev.qualbyy.drdlauncher.ui.Ds
import dev.qualbyy.drdlauncher.ui.FontManager
import dev.qualbyy.drdlauncher.ui.Haptics
import dev.qualbyy.drdlauncher.ui.L10n
import dev.qualbyy.drdlauncher.ui.MinimalDepthTransformer
import dev.qualbyy.drdlauncher.ui.OnboardingFlow
import dev.qualbyy.drdlauncher.ui.OverlaySheetHost
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import dev.qualbyy.drdlauncher.ui.SheetSurface
import dev.qualbyy.drdlauncher.ui.WallpaperThemeEngine
import dev.qualbyy.drdlauncher.ui.attachTextPress
import dev.qualbyy.drdlauncher.widget.WidgetRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var store: LauncherStore
    private lateinit var appRepo: AppRepository
    private lateinit var iconManager: AppIconManager
    private lateinit var weatherRepo: WeatherRepository
    private val aiClient = AiClient()
    private lateinit var appWidgetManager: AppWidgetManager
    private lateinit var appWidgetHost: AppWidgetHost
    private lateinit var renderer: WidgetRenderer
    private lateinit var sheetHost: OverlaySheetHost

    private lateinit var rootContainer: FrameLayout
    private lateinit var wallpaperImage: ImageView
    private lateinit var wallpaperScrim: View
    private lateinit var viewPager: ViewPager2
    private lateinit var pageIndicator: LinearLayout
    private lateinit var appDrawer: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var btnClearSearch: TextView
    private lateinit var drawerKicker: TextView
    private lateinit var drawerTitle: TextView
    private lateinit var btnCloseDrawer: TextView
    private lateinit var drawerHint: TextView
    private lateinit var appListView: RecyclerView
    private lateinit var alphabetScrubber: AlphabetScrubberView
    private lateinit var scrubberPreview: TextView
    private lateinit var onboardingContainer: FrameLayout

    private var rawApps: List<AppEntry> = emptyList()
    private var allApps: List<AppEntry> = emptyList()
    private var visibleApps: List<AppEntry> = emptyList()
    private var currentBoardWidgets: List<WidgetItem> = emptyList()
    private var currentFullWidgets: List<WidgetItem> = emptyList()
    private var pagesAdapter: PagesAdapter? = null
    private var currentDrawerRows: List<DrawerRow> = emptyList()
    private lateinit var drawerAdapter: AppListAdapter
    private var drawerOpen = false
    private var isResumed = false
    private var sheetBlurActive = false
    private var onboardingBlurActive = false
    private var cachedScrollDirection = ScrollDirection.HORIZONTAL
    private var cachedSwipeDownAction = SwipeDownAction.MENU
    private var activeOnboarding: OnboardingFlow? = null
    private var safeTopPx = 0
    private var safeBottomPx = 0
    private var loadedWallpaperPath = ""
    private var loadedWallpaperMtime = -1L
    private var editingWidgetId: String? = null
    private var pendingDeleteWidgetId: String? = null
    private var widgetEditBar: View? = null

    /** Live references to Home pinned-app TextViews for zero-flicker notification badge updates. */
    private val pinnedLabelViews = mutableMapOf<String, Triple<TextView, String, Boolean>>()

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshAppsAsync(rebuildHome = true)
        }
    }

    private val wallpaperColorsListener = WallpaperManager.OnColorsChangedListener { _, _ ->
        WallpaperThemeEngine.invalidateCache()
        rebuildPages()
    }

    private val notificationListener: () -> Unit = {
        refreshPinnedBadgesInPlace()
    }

    // Activity-level gesture tracking so Home swipes work even over clickable widgets & apps
    private var gestureDownX = 0f
    private var gestureDownY = 0f
    private var trackingHomeGesture = false
    private var trackingDrawerClose = false
    private var gestureTriggered = false

    private var pendingPhotoCallback: ((Uri) -> Unit)? = null
    private val pickPhotoLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val cb = pendingPhotoCallback
        pendingPhotoCallback = null
        if (uri != null) cb?.invoke(uri)
    }

    private var pendingLocationCallback: ((Boolean) -> Unit)? = null
    private val requestLocationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val cb = pendingLocationCallback
        pendingLocationCallback = null
        cb?.invoke(granted)
    }

    private fun requestCoarseLocation(onResult: (Boolean) -> Unit) {
        if (weatherRepo.hasLocationPermission()) {
            onResult(true)
            return
        }
        pendingLocationCallback = onResult
        requestLocationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    private var pendingFontCallback: ((Uri) -> Unit)? = null
    private val pickFontLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val cb = pendingFontCallback
        pendingFontCallback = null
        if (uri != null) cb?.invoke(uri)
    }

    private var pendingTextFileCallback: ((Uri) -> Unit)? = null
    private val pickTextFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val cb = pendingTextFileCallback
        pendingTextFileCallback = null
        if (uri != null) cb?.invoke(uri)
    }

    private var pendingExportHtmlContent: String? = null
    private val createHtmlLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val html = pendingExportHtmlContent
        pendingExportHtmlContent = null
        if (uri != null && html != null) {
            val ok = store.writeTextToUri(uri, html)
            Toast.makeText(
                this,
                if (ok) "виджет экспортирован" else "не удалось сохранить .html",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val createBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val ok = store.writeTextToUri(uri, store.exportBackupJson())
            Toast.makeText(
                this,
                if (ok) "бэкап сохранён" else "не удалось сохранить файл",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private var pendingSystemWidgetCallback: ((Int, String) -> Unit)? = null
    private var pendingSystemWidgetId: Int = -1
    private var pendingSystemWidgetLabel: String = ""
    private var pendingSystemWidgetInfo: AppWidgetProviderInfo? = null

    private val bindAppWidgetLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val id = pendingSystemWidgetId
        val info = pendingSystemWidgetInfo
        val label = pendingSystemWidgetLabel
        if (res.resultCode == Activity.RESULT_OK && id >= 0 && info != null) {
            finishSystemWidgetBind(id, info, label)
        } else {
            if (id >= 0) runCatching { appWidgetHost.deleteAppWidgetId(id) }
            clearPendingSystemWidget()
        }
    }

    private val configureAppWidgetLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val id = pendingSystemWidgetId
        val label = pendingSystemWidgetLabel
        val cb = pendingSystemWidgetCallback
        clearPendingSystemWidget()
        if (res.resultCode == Activity.RESULT_OK && id >= 0) {
            cb?.invoke(id, label)
        } else if (id >= 0) {
            runCatching { appWidgetHost.deleteAppWidgetId(id) }
        }
    }

    private fun clearPendingSystemWidget() {
        pendingSystemWidgetCallback = null
        pendingSystemWidgetId = -1
        pendingSystemWidgetLabel = ""
        pendingSystemWidgetInfo = null
    }

    private fun finishSystemWidgetBind(id: Int, info: AppWidgetProviderInfo, label: String) {
        if (info.configure != null) {
            val cfgIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = info.configure
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            }
            val launched = runCatching {
                configureAppWidgetLauncher.launch(cfgIntent)
                true
            }.getOrDefault(false)
            if (launched) return
        }
        val cb = pendingSystemWidgetCallback
        clearPendingSystemWidget()
        cb?.invoke(id, label)
    }

    private fun launchSystemWidgetPicker(onPicked: (Int, String) -> Unit) {
        val pm = packageManager
        val providers = runCatching { appWidgetManager.installedProviders }.getOrDefault(emptyList())
            .map { info ->
                val appLabel = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
                }.getOrDefault(info.provider.packageName)
                val widgetLabel = runCatching { info.loadLabel(pm) }.getOrNull().orEmpty()
                val title = if (widgetLabel.isNotBlank() && !widgetLabel.equals(appLabel, ignoreCase = true)) {
                    "$appLabel · $widgetLabel"
                } else {
                    appLabel
                }
                title to info
            }
            .sortedBy { it.first.lowercase() }

        if (providers.isEmpty()) {
            Toast.makeText(this, "системных виджетов не найдено", Toast.LENGTH_SHORT).show()
            return
        }

        sheetHost.showSystemWidgetPickerSheet(store, providers) { info, label ->
            val id = appWidgetHost.allocateAppWidgetId()
            pendingSystemWidgetCallback = onPicked
            pendingSystemWidgetId = id
            pendingSystemWidgetLabel = label
            pendingSystemWidgetInfo = info

            val allowed = runCatching { appWidgetManager.bindAppWidgetIdIfAllowed(id, info.provider) }
                .getOrDefault(false)
            if (allowed) {
                finishSystemWidgetBind(id, info, label)
            } else {
                val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                }
                runCatching { bindAppWidgetLauncher.launch(bindIntent) }.onFailure {
                    runCatching { appWidgetHost.deleteAppWidgetId(id) }
                    clearPendingSystemWidget()
                    Toast.makeText(this, "не удалось привязать виджет", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private val hideIndicatorRunnable = Runnable {
        pageIndicator.animate().alpha(0f).setDuration(320).start()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = LauncherStore(this)
        appRepo = AppRepository(this)
        iconManager = AppIconManager(this, store, appRepo)
        weatherRepo = WeatherRepository(this)
        appWidgetManager = AppWidgetManager.getInstance(this)
        appWidgetHost = AppWidgetHost(this, APPWIDGET_HOST_ID)
        val initAppearance = store.getAppearance()
        L10n.apply(initAppearance.language)
        Haptics.strength = initAppearance.hapticStrength
        applyFullscreen()

        rootContainer = findViewById(R.id.rootContainer)
        wallpaperImage = findViewById(R.id.wallpaperImage)
        wallpaperScrim = findViewById(R.id.wallpaperScrim)
        viewPager = findViewById(R.id.viewPager)
        pageIndicator = findViewById(R.id.pageIndicator)
        appDrawer = findViewById(R.id.appDrawer)
        searchInput = findViewById(R.id.searchInput)
        btnClearSearch = findViewById(R.id.btnClearSearch)
        drawerKicker = findViewById(R.id.drawerKicker)
        drawerTitle = findViewById(R.id.drawerTitle)
        btnCloseDrawer = findViewById(R.id.btnCloseDrawer)
        drawerHint = findViewById(R.id.drawerHint)
        appListView = findViewById(R.id.appList)
        alphabetScrubber = findViewById(R.id.alphabetScrubber)
        scrubberPreview = findViewById(R.id.scrubberPreview)
        onboardingContainer = findViewById(R.id.onboardingContainer)

        val sheetSurface = SheetSurface(this, findViewById(R.id.sheetContainer)) { active ->
            sheetBlurActive = active
            syncBackdropBlur()
        }
        sheetHost = OverlaySheetHost(this, sheetSurface)

        renderer = WidgetRenderer(
            context = this,
            store = store,
            appRepo = appRepo,
            aiClient = aiClient,
            scope = scope,
            onEditWidget = { item -> openWidgetStudio(item) },
            onQuickEditNote = { item ->
                sheetHost.showQuickNoteSheet(store, item) { refreshHomePageOnly() }
            },
            onWidgetGenerated = { rebuildPages(jumpToLast = true) },
            onOpenSettings = { openSettings() },
            onOpenAi = { openAiPage() },
            onOpenAppGrid = { item ->
                sheetHost.showAppGridSheet(
                    store = store,
                    item = item,
                    allApps = allApps,
                    iconManager = iconManager,
                    scope = scope,
                    onLaunchApp = { app -> launchAppEntry(app) },
                    onLongClickApp = { app -> openAppActions(app, fromDrawer = false) },
                    onEditWidget = { openWidgetStudio(item) }
                )
            },
            appWidgetHost = appWidgetHost,
            appWidgetManager = appWidgetManager,
            onJsPromptRequest = { title, def, cb ->
                sheetHost.showJsPromptSheet(store, title, def, cb)
            },
            iconManager = iconManager,
            weatherRepo = weatherRepo,
            onLongPressCompactWidget = { item ->
                editingWidgetId = item.id
                pendingDeleteWidgetId = null
                if (item.placement == WidgetPlacement.MINI) refreshHomePageOnly() else rebuildPages()
                syncWidgetEditBar()
            }
        )

        safeTopPx = dp(40)
        safeBottomPx = dp(24)
        setupInsetsListener()

        viewPager.setPageTransformer(MinimalDepthTransformer())
        viewPager.offscreenPageLimit = 1
        setupPagerCallbacks()

        applyWallpaper()
        setupDrawer()
        rebuildPages()
        registerSystemListeners()
        refreshAppsAsync(rebuildHome = true)
        handlePinShortcutIntent(intent)

        if (!store.isOnboardingDone()) {
            rootContainer.post { launchOnboarding() }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    onboardingContainer.visibility == View.VISIBLE -> activeOnboarding?.handleBack()
                    sheetHost.isOpen -> sheetHost.handleBack()
                    editingWidgetId != null -> clearWidgetEditMode()
                    drawerOpen -> toggleDrawer(false)
                    viewPager.currentItem != 0 -> viewPager.setCurrentItem(0, true)
                }
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (handlePinShortcutIntent(intent)) return
        if (onboardingContainer.visibility == View.VISIBLE) return
        if (sheetHost.isOpen) sheetHost.dismiss()
        if (drawerOpen) toggleDrawer(false)
        // Only jump back to page 0 if the launcher was already in foreground (repeat Home tap).
        // When returning from an app launched from a fullscreen widget, stay on that widget page.
        if (isResumed && viewPager.currentItem != 0) {
            viewPager.setCurrentItem(0, true)
        }
    }

    private fun handlePinShortcutIntent(intent: Intent?): Boolean {
        if (intent?.action != LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT) return false
        val la = getSystemService(LauncherApps::class.java) ?: return false
        val req = runCatching { la.getPinItemRequest(intent) }.getOrNull() ?: return false
        if (req.requestType != LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) return false
        val info = req.shortcutInfo ?: return false
        val accepted = runCatching { req.accept() }.getOrDefault(false)
        if (!accepted) return false
        val serial = appRepo.getUserSerial(info.userHandle)
        val label = (info.shortLabel ?: info.longLabel ?: info.id).toString()
        val entry = PinnedShortcutEntry(
            id = info.id,
            packageName = info.`package`,
            label = label,
            userSerial = serial
        )
        store.addPinnedShortcut(entry)
        val pinned = store.getPinnedPackages().toMutableList()
        if (entry.key !in pinned) {
            pinned.add(entry.key)
            store.setPinnedPackages(pinned)
        }
        applyAppTransforms(rawApps)
        rebuildPages()
        Toast.makeText(this, "ярлык «$label» добавлен", Toast.LENGTH_SHORT).show()
        return true
    }

    private fun launchAppEntry(app: AppEntry) {
        if (app.shortcutId.isNotBlank()) {
            val sc = store.getPinnedShortcuts().firstOrNull { it.key == app.key }
            if (sc != null) appRepo.launchPinnedShortcut(sc)
        } else {
            appRepo.launch(app.packageName, app.activityName, app.userSerial)
        }
    }

    private fun openAppActions(app: AppEntry, fromDrawer: Boolean) {
        val pinnedKeys = store.getPinnedPackages()
        val pinned = app.key in pinnedKeys || app.packageName in pinnedKeys
        val alias = store.getAppAliases()[app.key] ?: store.getAppAliases()[app.packageName] ?: ""
        val shortcuts = if (app.shortcutId.isBlank()) appRepo.getShortcuts(app.packageName, app.userSerial) else emptyList()
        val canUninstall = app.shortcutId.isBlank() && appRepo.canUninstall(app.packageName, app.userSerial)
        sheetHost.showAppActionSheet(
            store = store,
            app = app,
            isPinned = pinned,
            currentAlias = alias,
            shortcuts = shortcuts,
            canUninstall = canUninstall,
            onLaunchShortcut = { sc ->
                if (fromDrawer) toggleDrawer(false)
                appRepo.launchShortcut(sc)
            },
            onPickCustomIcon = { onPicked ->
                launchPhotoPicker { uri ->
                    val path = store.importIconPng(uri, app.key)
                    if (path != null) {
                        iconManager.invalidateCache()
                        onPicked(path)
                    } else {
                        Toast.makeText(this, "не удалось импортировать иконку", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onUninstall = {
                if (app.shortcutId.isNotBlank()) {
                    store.removePinnedShortcut(app.key)
                    store.setPinnedPackages(store.getPinnedPackages().filterNot { it == app.key })
                    applyAppTransforms(rawApps)
                    rebuildPages()
                } else {
                    runCatching { startActivity(appRepo.buildUninstallIntent(app)) }
                }
            },
            onAppDetails = {
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", app.packageName, null)
                        }
                    )
                }
            },
            onChanged = {
                iconManager.invalidateCache()
                applyAppTransforms(rawApps)
                val appCfg = store.getAppearance()
                val pal = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), appCfg)
                if (fromDrawer) {
                    applyDrawerTheme(appCfg, pal)
                    submitDrawerList(searchInput.text.toString(), appCfg, pal)
                }
                refreshHomePageOnly()
            }
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFullscreen()
    }

    override fun onStart() {
        super.onStart()
        runCatching { appWidgetHost.startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { appWidgetHost.stopListening() }
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        applyFullscreen()
        refreshPinnedBadgesInPlace()
        if (rawApps.isEmpty()) {
            refreshAppsAsync(rebuildHome = true)
        }
    }

    override fun onPause() {
        isResumed = false
        super.onPause()
    }

    private fun registerSystemListeners() {
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            registerReceiver(packageReceiver, filter)
        }
        runCatching {
            WallpaperManager.getInstance(this)
                .addOnColorsChangedListener(wallpaperColorsListener, Handler(Looper.getMainLooper()))
        }
        appRepo.registerLauncherCallback {
            runOnUiThread { refreshAppsAsync(rebuildHome = true) }
        }
        AperturaNotificationService.addListener(notificationListener)
    }

    private fun syncBackdropBlur() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val blurAllowed = store.getAppearance().blurEnabled
            val blur = blurAllowed && (drawerOpen || sheetBlurActive || onboardingBlurActive)
            val effect = if (blur) RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP) else null
            viewPager.setRenderEffect(effect)
            wallpaperImage.setRenderEffect(effect)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val inOnboarding = onboardingContainer.visibility == View.VISIBLE
        if (inOnboarding || sheetHost.isOpen) {
            trackingHomeGesture = false
            trackingDrawerClose = false
            return super.dispatchTouchEvent(ev)
        }

        val screenW = resources.displayMetrics.widthPixels.toFloat()
        val screenH = resources.displayMetrics.heightPixels.toFloat()
        val sideDeadZone = dp(20).toFloat()
        val scrubberDeadZone = dp(58).toFloat()
        val bottomDeadZone = dp(24).toFloat()

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureDownX = ev.rawX
                gestureDownY = ev.rawY
                gestureTriggered = false
                val safeArea = ev.rawX in sideDeadZone..(screenW - sideDeadZone) &&
                    ev.rawY < screenH - bottomDeadZone
                val drawerSafeArea = ev.rawX in sideDeadZone..(screenW - scrubberDeadZone) &&
                    ev.rawY < screenH - bottomDeadZone
                val overScrollableHomeList = !drawerOpen &&
                    viewPager.currentItem == 0 &&
                    cachedScrollDirection == ScrollDirection.HORIZONTAL &&
                    findScrollableViewUnder(viewPager, ev.rawX, ev.rawY) != null
                trackingHomeGesture = !drawerOpen && viewPager.currentItem == 0 && safeArea && !overScrollableHomeList
                trackingDrawerClose = drawerOpen && !appListView.canScrollVertically(-1) && drawerSafeArea
            }
            MotionEvent.ACTION_MOVE -> {
                if (!gestureTriggered) {
                    val dx = ev.rawX - gestureDownX
                    val dy = ev.rawY - gestureDownY
                    val threshold = dp(44).toFloat()

                    if (trackingDrawerClose && dy > threshold * 1.3f && abs(dy) > abs(dx) * 1.4f) {
                        gestureTriggered = true
                        trackingDrawerClose = false
                        cancelChildTouches(ev)
                        Haptics.tick(appDrawer)
                        toggleDrawer(false)
                        return true
                    }

                    if (trackingHomeGesture) {
                        if (cachedScrollDirection == ScrollDirection.HORIZONTAL) {
                            if (abs(dy) > threshold && abs(dy) > abs(dx) * 1.35f) {
                                gestureTriggered = true
                                trackingHomeGesture = false
                                cancelChildTouches(ev)
                                if (dy < 0f) {
                                    toggleDrawer(true)
                                } else {
                                    Haptics.tick(viewPager)
                                    if (cachedSwipeDownAction == SwipeDownAction.NOTIFICATIONS) {
                                        expandNotificationShade()
                                    } else {
                                        openCommandMenu()
                                    }
                                }
                                return true
                            }
                        } else {
                            if (abs(dx) > threshold && abs(dx) > abs(dy) * 1.35f) {
                                gestureTriggered = true
                                trackingHomeGesture = false
                                cancelChildTouches(ev)
                                if (dx > 0f) {
                                    toggleDrawer(true)
                                } else {
                                    Haptics.tick(viewPager)
                                    openCommandMenu()
                                }
                                return true
                            }
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                trackingHomeGesture = false
                trackingDrawerClose = false
                if (gestureTriggered) {
                    gestureTriggered = false
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    private fun expandNotificationShade() {
        val expanded = runCatching {
            val sbService = getSystemService("statusbar")
            val clazz = Class.forName("android.app.StatusBarManager")
            clazz.getMethod("expandNotificationsPanel").invoke(sbService)
            true
        }.getOrDefault(false)
        if (!expanded) {
            openCommandMenu()
        }
    }

    private fun cancelChildTouches(ev: MotionEvent) {
        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    private val hitLocation = IntArray(2)
    private fun findScrollableViewUnder(view: View, rawX: Float, rawY: Float): View? {
        if (view.visibility != View.VISIBLE) return null
        view.getLocationOnScreen(hitLocation)
        val left = hitLocation[0].toFloat()
        val top = hitLocation[1].toFloat()
        if (rawX < left || rawX > left + view.width || rawY < top || rawY > top + view.height) {
            return null
        }
        if (view is ViewGroup) {
            for (i in view.childCount - 1 downTo 0) {
                val found = findScrollableViewUnder(view.getChildAt(i), rawX, rawY)
                if (found != null) return found
            }
        }
        if (view !== viewPager && view.parent !is ViewPager2 &&
            (view is ScrollView || view is RecyclerView || view is android.webkit.WebView || view is android.widget.AbsListView) &&
            (view.canScrollVertically(1) || view.canScrollVertically(-1))
        ) {
            return view
        }
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        renderer.destroyWebViews(viewPager)
        AperturaNotificationService.removeListener(notificationListener)
        appRepo.unregisterLauncherCallback()
        runCatching { unregisterReceiver(packageReceiver) }
        runCatching {
            WallpaperManager.getInstance(this).removeOnColorsChangedListener(wallpaperColorsListener)
        }
        pageIndicator.removeCallbacks(hideIndicatorRunnable)
        scope.cancel()
    }

    private fun applyFullscreen() {
        val appearance = store.getAppearance()
        val palette = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), appearance)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = palette.isLightBackdrop
            isAppearanceLightNavigationBars = palette.isLightBackdrop
            // Keep navigationBars transparent & visible so Android never swallows the first Back edge-swipe
            show(WindowInsetsCompat.Type.navigationBars())
            if (appearance.showStatusBar) {
                show(WindowInsetsCompat.Type.statusBars())
            } else {
                hide(WindowInsetsCompat.Type.statusBars())
            }
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun setupInsetsListener() {
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val cutout = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.displayCutout())
            val nav = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val newTop = max(dp(24), cutout.top + dp(8))
            val newBottom = max(dp(18), nav.bottom)

            if (newTop != safeTopPx || newBottom != safeBottomPx) {
                safeTopPx = newTop
                safeBottomPx = newBottom
                renderer.safeTopPx = safeTopPx
                renderer.safeBottomPx = safeBottomPx
                rebuildPages()
            }
            appDrawer.setPadding(
                dp(24),
                safeTopPx + dp(12),
                dp(16),
                max(safeBottomPx, ime.bottom) + dp(12)
            )
            insets
        }
        ViewCompat.requestApplyInsets(rootContainer)
    }

    private fun applyAppTransforms(raw: List<AppEntry>) {
        rawApps = raw
        val aliases = store.getAppAliases()
        val hidden = store.getHiddenPackages()
        val shortcutEntries = store.getPinnedShortcuts().map { sc ->
            AppEntry(
                label = sc.label,
                packageName = sc.packageName,
                activityName = "",
                userSerial = sc.userSerial,
                isWorkProfile = sc.userSerial != 0L,
                shortcutId = sc.id
            )
        }
        allApps = (raw + shortcutEntries).map { entry ->
            val alias = aliases[entry.key] ?: aliases[entry.packageName]
            if (alias != null) entry.copy(label = alias) else entry
        }.sortedBy { it.label.lowercase() }
        visibleApps = allApps.filterNot { it.key in hidden || it.packageName in hidden }
        val pinnedSet = store.getPinnedPackages().toSet()
        if (pinnedSet.isNotEmpty() && visibleApps.isNotEmpty()) {
            val labelMap = buildMap {
                visibleApps.filter { it.key in pinnedSet || it.packageName in pinnedSet }.forEach {
                    put(it.key, it.label)
                }
            }
            if (labelMap.isNotEmpty()) store.savePinnedLabelCache(labelMap)
        }
    }

    private fun refreshAppsAsync(rebuildHome: Boolean = false) {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { appRepo.loadApps() }
            val changed = loaded != rawApps
            applyAppTransforms(loaded)
            if (drawerOpen || changed) {
                val appearance = store.getAppearance()
                val palette = WallpaperThemeEngine.resolvePalette(this@MainActivity, store.getWallpaperConfig(), appearance)
                applyDrawerTheme(appearance, palette)
                submitDrawerList(searchInput.text.toString(), appearance, palette)
            }
            if (rebuildHome || changed) {
                rebuildPages()
            }
        }
    }

    private fun applyWallpaper() {
        val cfg = store.getWallpaperConfig()
        wallpaperScrim.alpha = cfg.scrimAlpha
        WallpaperThemeEngine.invalidateCache()

        val file = cfg.customImagePath.takeIf { it.isNotBlank() }?.let(::File)
        if (file == null || !file.exists()) {
            loadedWallpaperPath = ""
            loadedWallpaperMtime = -1L
            wallpaperImage.setImageDrawable(null)
            wallpaperImage.visibility = View.GONE
            return
        }

        val mtime = file.lastModified()
        if (loadedWallpaperPath == file.absolutePath && loadedWallpaperMtime == mtime) {
            wallpaperImage.visibility = View.VISIBLE
            return
        }
        val targetPath = file.absolutePath
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(targetPath) }
            if (bmp != null && store.getWallpaperConfig().customImagePath == targetPath) {
                loadedWallpaperPath = targetPath
                loadedWallpaperMtime = mtime
                wallpaperImage.setImageBitmap(bmp)
                wallpaperImage.visibility = View.VISIBLE
            }
        }
    }

    private fun launchPhotoPicker(onPicked: (Uri) -> Unit) {
        pendingPhotoCallback = onPicked
        pickPhotoLauncher.launch(arrayOf("image/*"))
    }

    private fun launchFontPicker(onPicked: (Uri) -> Unit) {
        pendingFontCallback = onPicked
        pickFontLauncher.launch(arrayOf("*/*"))
    }

    private fun launchTextFilePicker(onPicked: (Uri) -> Unit) {
        pendingTextFileCallback = onPicked
        pickTextFileLauncher.launch(arrayOf("text/*", "application/json", "*/*"))
    }

    private fun exportHtmlFile(fileName: String, html: String) {
        pendingExportHtmlContent = html
        createHtmlLauncher.launch(fileName)
    }

    private fun exportBackup() {
        createBackupLauncher.launch("apertura-backup.json")
    }

    private fun importBackup() {
        launchTextFilePicker { uri ->
            val raw = store.readTextFromUri(uri)
            if (raw == null) {
                Toast.makeText(this, "не удалось прочитать файл", Toast.LENGTH_SHORT).show()
                return@launchTextFilePicker
            }
            store.importBackupJson(raw).onSuccess {
                val restoredAppearance = store.getAppearance()
                L10n.apply(restoredAppearance.language)
                Haptics.strength = restoredAppearance.hapticStrength
                WallpaperThemeEngine.invalidateCache()
                applyAppTransforms(rawApps)
                applyWallpaper()
                applyFullscreen()
                syncBackdropBlur()
                rebuildPages()
                sheetHost.dismiss()
                Toast.makeText(this, "бэкап восстановлен", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(this, "ошибка бэкапа: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun launchOnboarding() {
        onboardingBlurActive = true
        syncBackdropBlur()
        val flow = OnboardingFlow(
            context = this,
            container = onboardingContainer,
            store = store,
            appsProvider = { allApps },
            onPickPhoto = ::launchPhotoPicker,
            onPickFont = ::launchFontPicker,
            onWallpaperChanged = { applyWallpaper(); rebuildPages() },
            onAppearanceChanged = { applyFullscreen(); rebuildPages() },
            onFinished = {
                activeOnboarding = null
                onboardingBlurActive = false
                syncBackdropBlur()
                applyAppTransforms(rawApps)
                applyWallpaper()
                applyFullscreen()
                rebuildPages()
            }
        )
        activeOnboarding = flow
        flow.start(safeTopPx, safeBottomPx)
    }

    private fun clearWidgetEditMode() {
        if (editingWidgetId == null && widgetEditBar == null) return
        editingWidgetId = null
        pendingDeleteWidgetId = null
        syncWidgetEditBar()
        if (viewPager.currentItem == 0) refreshHomePageOnly() else rebuildPages()
    }

    private fun cycleWidgetDimensions(item: WidgetItem): Pair<Int, Int> {
        val presets = listOf(1 to 1, 2 to 1, 2 to 2, 3 to 2, 4 to 2, 4 to 3, 4 to 4)
        val cur = item.effectiveCols to item.effectiveRows
        val idx = presets.indexOf(cur)
        return presets[(idx + 1) % presets.size]
    }

    /** Clean accent selection border + real drag-and-drop with an accent drop-target square. */
    @SuppressLint("ClickableViewAccessibility")
    private fun wrapTileEditOverlay(
        card: View,
        item: WidgetItem,
        grid: GridLayout,
        groupWidgets: List<WidgetItem>,
        myIndex: Int,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val holder = FrameLayout(this)
        holder.addView(
            card,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val accentFill = (0x38 shl 24) or (palette.accent and 0x00FFFFFF)
        val borderView = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(0x18FFFFFF)
                setStroke(dp(2), palette.accent)
            }
        }
        holder.addView(
            borderView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        var downRawX = 0f
        var downRawY = 0f
        var dragging = false
        var targetIndex = myIndex
        var dropIndicator: View? = null
        val slop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()

        fun ensureDropIndicator(): View {
            dropIndicator?.let { return it }
            val v = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(accentFill)
                    setStroke(dp(2), palette.accent)
                }
                elevation = dp(4).toFloat()
            }
            rootContainer.addView(v, FrameLayout.LayoutParams(1, 1))
            dropIndicator = v
            return v
        }

        fun clearDropIndicator() {
            dropIndicator?.let { rootContainer.removeView(it) }
            dropIndicator = null
        }

        fun updateDropTarget(dragCenterX: Float, dragCenterY: Float) {
            val rootLoc = IntArray(2)
            rootContainer.getLocationOnScreen(rootLoc)
            val childLoc = IntArray(2)
            var bestIdx = myIndex
            var bestDist = Float.MAX_VALUE
            var bestLeft = 0
            var bestTop = 0
            var bestW = holder.width
            var bestH = holder.height

            val count = minOf(grid.childCount, groupWidgets.size)
            for (i in 0 until count) {
                val child = grid.getChildAt(i)
                child.getLocationOnScreen(childLoc)
                val cx = childLoc[0] + child.width / 2f
                val cy = childLoc[1] + child.height / 2f
                val dx = dragCenterX - cx
                val dy = dragCenterY - cy
                val d = dx * dx + dy * dy
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = i
                    bestLeft = childLoc[0] - rootLoc[0]
                    bestTop = childLoc[1] - rootLoc[1]
                    bestW = child.width
                    bestH = child.height
                }
            }
            if (bestIdx != targetIndex) {
                targetIndex = bestIdx
                Haptics.tick(holder)
            }
            val ind = ensureDropIndicator()
            ind.layoutParams = FrameLayout.LayoutParams(bestW, bestH).apply {
                leftMargin = bestLeft
                topMargin = bestTop
            }
            ind.requestLayout()
        }

        borderView.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    dragging = false
                    targetIndex = myIndex
                    holder.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                        dragging = true
                        holder.elevation = dp(16).toFloat()
                        holder.alpha = 0.85f
                        holder.bringToFront()
                    }
                    if (dragging) {
                        holder.translationX = dx
                        holder.translationY = dy
                        val loc = IntArray(2)
                        holder.getLocationOnScreen(loc)
                        updateDropTarget(loc[0] + holder.width / 2f, loc[1] + holder.height / 2f)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    holder.parent?.requestDisallowInterceptTouchEvent(false)
                    clearDropIndicator()
                    holder.translationX = 0f
                    holder.translationY = 0f
                    holder.elevation = 0f
                    holder.alpha = 1f
                    if (dragging && targetIndex != myIndex && targetIndex in groupWidgets.indices) {
                        val ids = groupWidgets.map { it.id }.toMutableList()
                        val movedId = ids.removeAt(myIndex)
                        ids.add(targetIndex, movedId)
                        store.reorderPlacementGroup(item.placement, ids)
                        Haptics.confirm(holder)
                        if (item.placement == WidgetPlacement.MINI) refreshHomePageOnly() else rebuildPages()
                        syncWidgetEditBar()
                    }
                    dragging = false
                    true
                }
                else -> false
            }
        }
        return holder
    }

    /** Spacious bottom Metro action bar for inline widget editing (large >=48dp touch targets for any tile size). */
    private fun syncWidgetEditBar() {
        widgetEditBar?.let { rootContainer.removeView(it) }
        widgetEditBar = null
        val id = editingWidgetId ?: return
        val item = store.getWidgets().firstOrNull { it.id == id } ?: run {
            editingWidgetId = null
            return
        }
        val appearance = store.getAppearance()
        val palette = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), appearance)

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            setBackgroundColor(palette.sheetBg)
            setPadding(dp(16), dp(10), dp(16), safeBottomPx + dp(12))
            elevation = dp(12).toFloat()
        }

        // Top hairline
        bar.addView(View(this).apply {
            setBackgroundColor(palette.accent)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)).apply {
                bottomMargin = dp(8)
            }
        })

        // Header: widget title + current WxH + Done
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "${item.title.ifBlank { L10n.kindLabel(item.kind) }}  ·  ${item.effectiveCols}×${item.effectiveRows}"
            Ds.applyMicro(this, appearance, palette.sheetInkSecondary)
            textSize = 11.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "✓ ${L10n.done}"
            Ds.applyLabel(this, appearance, palette.accent, 13f)
            minimumHeight = dp(44)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
            setOnClickListener {
                Haptics.tick(it)
                clearWidgetEditMode()
            }
        })
        bar.addView(header)

        // Spacious action row with >=48dp buttons
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun barBtn(label: String, tint: Int = palette.sheetInk, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            Ds.applyLabel(this, appearance, tint, 13.5f)
            gravity = Gravity.CENTER
            minimumHeight = dp(Ds.TOUCH_MIN_DP)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(if (palette.isLightBackdrop) 0x10000000 else 0x14FFFFFF)
                setStroke(1, palette.sheetHairline)
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(Ds.TOUCH_MIN_DP), 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                Haptics.tick(it)
                onClick()
            }
        }

        actions.addView(barBtn("${item.effectiveCols}×${item.effectiveRows} ↘", tint = palette.accent) {
            val (nextC, nextR) = cycleWidgetDimensions(item)
            store.upsertWidget(
                item.copy(
                    spanCols = nextC,
                    spanRows = nextR,
                    span = WidgetSpan.fromDimensions(nextC, nextR)
                )
            )
            if (item.placement == WidgetPlacement.MINI) refreshHomePageOnly() else rebuildPages()
            syncWidgetEditBar()
        })
        actions.addView(barBtn("меню") {
            editingWidgetId = null
            pendingDeleteWidgetId = null
            syncWidgetEditBar()
            openWidgetStudio(item)
        })
        val isConfirmDel = pendingDeleteWidgetId == item.id
        actions.addView(
            barBtn(if (isConfirmDel) "точно?" else "✕", tint = 0xFFD92B2B.toInt()) {
                if (pendingDeleteWidgetId == item.id) {
                    if (item.kind == WidgetKind.SYSTEM_WIDGET && item.appWidgetId >= 0) {
                        runCatching { appWidgetHost.deleteAppWidgetId(item.appWidgetId) }
                    }
                    store.deleteWidget(item.id)
                    editingWidgetId = null
                    pendingDeleteWidgetId = null
                    syncWidgetEditBar()
                    rebuildPages()
                } else {
                    pendingDeleteWidgetId = item.id
                    syncWidgetEditBar()
                }
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
            }
        )

        bar.addView(actions)
        rootContainer.addView(
            bar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        widgetEditBar = bar
    }

    private fun openCommandMenu(initialTab: Int = 0) {
        sheetHost.showSettingsHub(
            store = store,
            aiClient = aiClient,
            scope = scope,
            renderer = renderer,
            allApps = allApps,
            iconManager = iconManager,
            weatherRepo = weatherRepo,
            onRequestLocation = ::requestCoarseLocation,
            onPickPhoto = ::launchPhotoPicker,
            onPickFont = ::launchFontPicker,
            onPickTextFile = ::launchTextFilePicker,
            onPickSystemWidget = ::launchSystemWidgetPicker,
            onDeleteSystemWidget = { id -> runCatching { appWidgetHost.deleteAppWidgetId(id) } },
            onExportHtml = ::exportHtmlFile,
            onExportBackup = ::exportBackup,
            onImportBackup = ::importBackup,
            onModeChanged = { rebuildPages() },
            onWallpaperChanged = { applyWallpaper(); applyFullscreen(); rebuildPages() },
            onScrimChanged = { alpha -> wallpaperScrim.alpha = alpha },
            onAppearanceChanged = {
                val appCfg = store.getAppearance()
                val prevLang = L10n.currentCode()
                L10n.apply(appCfg.language)
                Haptics.strength = appCfg.hapticStrength
                iconManager.invalidateCache()
                applyFullscreen()
                syncBackdropBlur()
                rebuildPages()
                if (L10n.currentCode() != prevLang && sheetHost.isOpen) {
                    sheetHost.dismiss()
                    openCommandMenu(initialTab = 5)
                }
            },
            onWidgetsChanged = { applyAppTransforms(rawApps); rebuildPages() },
            onRelaunchOnboarding = { launchOnboarding() },
            initialTab = initialTab
        )
    }

    private fun openWidgetStudio(
        existing: WidgetItem?,
        defaultPlacement: WidgetPlacement = WidgetPlacement.FULLSCREEN
    ) {
        sheetHost.showWidgetStudio(
            store = store,
            aiClient = aiClient,
            scope = scope,
            renderer = renderer,
            installedApps = allApps,
            existing = existing,
            weatherRepo = weatherRepo,
            onRequestLocation = ::requestCoarseLocation,
            onPickPhoto = ::launchPhotoPicker,
            onPickTextFile = ::launchTextFilePicker,
            onExportHtml = ::exportHtmlFile,
            onSaved = { rebuildPages() },
            defaultPlacement = defaultPlacement,
            onPickSystemWidget = ::launchSystemWidgetPicker,
            onDeleteSystemWidget = { id -> runCatching { appWidgetHost.deleteAppWidgetId(id) } }
        )
    }

    private fun openSettings() {
        openCommandMenu(initialTab = 4)
    }

    private fun openAiPage(initialPrompt: String? = null) {
        if (!initialPrompt.isNullOrBlank()) {
            renderer.queueAiPrompt(initialPrompt)
        }
        val idx = currentFullWidgets.indexOfFirst { it.kind == WidgetKind.AI_CHAT }
        if (idx >= 0) {
            if (!initialPrompt.isNullOrBlank()) {
                rebuildPages()
            }
            val boardOffset = if (currentBoardWidgets.isNotEmpty()) 1 else 0
            viewPager.setCurrentItem(idx + 1 + boardOffset, true)
        } else {
            openSettings()
        }
    }

    private fun handleDoubleTap(appearance: AppearanceConfig) {
        when (appearance.doubleTapAction) {
            DoubleTapAction.AI -> openAiPage()
            DoubleTapAction.SEARCH -> toggleDrawer(true, forceKeyboard = true)
            DoubleTapAction.MENU -> openCommandMenu()
            DoubleTapAction.NONE -> Unit
        }
    }

    private fun setupPagerCallbacks() {
        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                val count = (viewPager.adapter?.itemCount ?: 1).coerceAtLeast(1)
                if (count > 1 && cachedScrollDirection == ScrollDirection.HORIZONTAL) {
                    val fraction = ((position + positionOffset) / (count - 1).toFloat()).coerceIn(0f, 1f)
                    runCatching {
                        WallpaperManager.getInstance(this@MainActivity)
                            .setWallpaperOffsets(window.decorView.windowToken, fraction, 0.5f)
                    }
                }
            }

            override fun onPageSelected(position: Int) {
                updatePageIndicator(position)
            }
        })
    }

    private fun updatePageIndicator(activePos: Int) {
        val count = viewPager.adapter?.itemCount ?: 1
        pageIndicator.removeAllViews()
        if (count <= 1) {
            pageIndicator.alpha = 0f
            return
        }
        val isVert = cachedScrollDirection == ScrollDirection.VERTICAL
        pageIndicator.orientation = if (isVert) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        pageIndicator.layoutParams = (pageIndicator.layoutParams as FrameLayout.LayoutParams).apply {
            if (isVert) {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                marginEnd = dp(10)
                bottomMargin = 0
            } else {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                marginEnd = 0
                bottomMargin = safeBottomPx + dp(4)
            }
        }
        val palette = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), store.getAppearance())
        for (i in 0 until count) {
            val active = i == activePos
            pageIndicator.addView(View(this).apply {
                setBackgroundColor(if (active) palette.inkPrimary else palette.hairlineStrong)
                layoutParams = LinearLayout.LayoutParams(
                    dp(if (isVert) 2 else if (active) 16 else 6),
                    dp(if (isVert) if (active) 16 else 6 else 2)
                ).apply {
                    if (isVert) {
                        topMargin = dp(3)
                        bottomMargin = dp(3)
                    } else {
                        marginStart = dp(3)
                        marginEnd = dp(3)
                    }
                }
            })
        }
        pageIndicator.removeCallbacks(hideIndicatorRunnable)
        pageIndicator.animate().alpha(1f).setDuration(140).start()
        pageIndicator.postDelayed(hideIndicatorRunnable, 1400L)
    }

    private fun takeMiniWidgetsWithinSlots(allWidgets: List<WidgetItem>, slotLimit: Int): List<WidgetItem> {
        val minis = allWidgets.filter { it.placement == WidgetPlacement.MINI }
        val maxUnits = (slotLimit * 4).coerceAtLeast(4)
        val result = mutableListOf<WidgetItem>()
        var usedUnits = 0
        for (w in minis) {
            val weight = w.slotUnits
            if (result.isEmpty() || usedUnits + weight <= maxUnits) {
                result.add(w)
                usedUnits += weight
            } else {
                break
            }
        }
        return result
    }

    private fun refreshHomePageOnly() {
        val adapter = pagesAdapter
        val appearance = store.getAppearance()
        val allWidgets = store.getWidgets()
        val miniWidgets = takeMiniWidgetsWithinSlots(allWidgets, appearance.miniWidgetLimit.coerceIn(2, 6))
        val boardWidgets = allWidgets.filter { it.placement == WidgetPlacement.BOARD }
        val fullWidgets = allWidgets.filter { it.placement == WidgetPlacement.FULLSCREEN }

        if (adapter != null &&
            appearance.scrollDirection == cachedScrollDirection &&
            boardWidgets == currentBoardWidgets &&
            fullWidgets == currentFullWidgets
        ) {
            val palette = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), appearance)
            adapter.updateHome(miniWidgets, appearance, palette)
            adapter.notifyItemChanged(0)
        } else {
            rebuildPages()
        }
    }

    private fun rebuildPages(jumpToLast: Boolean = false) {
        renderer.destroyWebViews(viewPager)
        val appearance = store.getAppearance()
        cachedScrollDirection = appearance.scrollDirection
        cachedSwipeDownAction = appearance.swipeDownAction
        val desiredOrientation = if (appearance.scrollDirection == ScrollDirection.VERTICAL) {
            ViewPager2.ORIENTATION_VERTICAL
        } else {
            ViewPager2.ORIENTATION_HORIZONTAL
        }
        if (viewPager.orientation != desiredOrientation) {
            viewPager.orientation = desiredOrientation
        }

        val allWidgets = store.getWidgets()
        val miniWidgets = takeMiniWidgetsWithinSlots(allWidgets, appearance.miniWidgetLimit.coerceIn(2, 6))
        val boardWidgets = allWidgets.filter { it.placement == WidgetPlacement.BOARD }
        val fullWidgets = allWidgets.filter { it.placement == WidgetPlacement.FULLSCREEN }
        currentBoardWidgets = boardWidgets
        currentFullWidgets = fullWidgets

        val boardOffset = if (boardWidgets.isNotEmpty()) 1 else 0
        val totalPages = 1 + boardOffset + fullWidgets.size
        val targetPage = if (jumpToLast && fullWidgets.isNotEmpty()) {
            totalPages - 1
        } else {
            viewPager.currentItem.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        }

        val palette = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), appearance)
        val adapter = PagesAdapter(miniWidgets, boardWidgets, fullWidgets, appearance, palette)
        pagesAdapter = adapter
        viewPager.adapter = adapter
        if (targetPage > 0) {
            viewPager.setCurrentItem(targetPage, jumpToLast)
        }
    }

    private fun formatPinnedLabel(
        baseLabel: String,
        packageName: String,
        style: NotificationBadgeStyle,
        alignment: HomeAlignment = HomeAlignment.LEFT
    ): String {
        if (style == NotificationBadgeStyle.OFF) return baseLabel
        val count = AperturaNotificationService.notificationCounts[packageName] ?: 0
        if (count <= 0) return baseLabel
        val onLeft = alignment == HomeAlignment.RIGHT
        return when (style) {
            NotificationBadgeStyle.DOT -> if (onLeft) "•  $baseLabel" else "$baseLabel  •"
            NotificationBadgeStyle.COUNT -> if (onLeft) "$count ·  $baseLabel" else "$baseLabel  · $count"
            NotificationBadgeStyle.OFF -> baseLabel
        }
    }

    private fun refreshPinnedBadgesInPlace() {
        val appearance = store.getAppearance()
        val palette = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), appearance)
        pinnedLabelViews.forEach { (pkg, triple) ->
            val (tv, baseLabel, isWork) = triple
            val formatted = formatPinnedLabel(baseLabel, pkg, appearance.notificationBadgeStyle, appearance.homeAlignment)
            tv.text = if (isWork) Ds.withWorkBadge(this, formatted, palette.inkPrimary) else formatted
        }
    }

    private fun buildDrawerRows(query: String, appearance: AppearanceConfig): List<DrawerRow> {
        val trimmed = query.trim()
        val rows = mutableListOf<DrawerRow>()

        if (trimmed.isNotEmpty() && appearance.searchCalculator) {
            val calc = SmartSearch.evaluateCalculator(trimmed)
            if (calc != null) {
                rows.add(DrawerRow.Calc(trimmed, calc))
            }
        }

        val matched = if (trimmed.isEmpty()) {
            visibleApps
        } else {
            visibleApps.filter { SmartSearch.matchesApp(it.label, trimmed) }
        }

        if (trimmed.isEmpty()) {
            var lastLetter: Char? = null
            matched.forEach { app ->
                val ch = app.label.trim().firstOrNull()?.uppercaseChar() ?: '#'
                if (ch != lastLetter) {
                    lastLetter = ch
                    rows.add(DrawerRow.Header(ch))
                }
                rows.add(DrawerRow.App(app))
            }
        } else {
            matched.forEach { rows.add(DrawerRow.App(it)) }
            if (matched.isEmpty()) {
                rows.add(DrawerRow.AskAi(trimmed))
                rows.add(DrawerRow.SearchWeb(trimmed))
            }
        }
        return rows
    }

    private fun submitDrawerList(
        query: String,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): List<AppEntry> {
        val rows = buildDrawerRows(query, appearance)
        currentDrawerRows = rows
        drawerAdapter.submit(rows, store.getPinnedPackages().toSet(), appearance, palette)
        return rows.mapNotNull { (it as? DrawerRow.App)?.entry }
    }

    private fun applyDrawerTheme(
        appearance: AppearanceConfig = store.getAppearance(),
        palette: ResolvedPalette = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), appearance)
    ) {
        appDrawer.setBackgroundColor(palette.sheetBg)
        Ds.applyKicker(drawerKicker, appearance, palette.sheetInkMuted)
        drawerTitle.text = L10n.appsTitle
        Ds.applyPageTitle(drawerTitle, appearance, palette.sheetInk)
        searchInput.hint = L10n.searchHint
        Ds.applyBody(searchInput, appearance, palette.sheetInk, 16f)
        searchInput.setHintTextColor(palette.sheetInkMuted)

        val line = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(palette.sheetHairline)
        }
        searchInput.background = LayerDrawable(arrayOf(line)).apply {
            setLayerGravity(0, Gravity.BOTTOM)
            setLayerHeight(0, dp(1))
        }

        Ds.applyLabel(btnClearSearch, appearance, palette.sheetInkMuted, 14f)
        btnCloseDrawer.text = L10n.close
        Ds.applyLabel(btnCloseDrawer, appearance, palette.sheetInkSecondary, 13f)
        Ds.applyMicro(drawerHint, appearance, palette.sheetInkMuted)

        scrubberPreview.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(palette.accent)
        }
        Ds.applyTitle(scrubberPreview, appearance, Ds.contrastInkFor(palette.accent), 26f)

        val letters = visibleApps
            .mapNotNull { it.label.trim().firstOrNull()?.uppercaseChar() }
            .distinct()
        alphabetScrubber.configure(
            newLetters = letters,
            palette = palette,
            typeface = FontManager.meta(this, appearance, 500),
            onSelect = { ch, relY ->
                scrubberPreview.text = ch.toString()
                scrubberPreview.visibility = View.VISIBLE
                val parentH = (scrubberPreview.parent as? View)?.height ?: 0
                if (parentH > 0) {
                    val previewH = scrubberPreview.height.takeIf { it > 0 } ?: dp(64)
                    val targetY = ((relY * parentH) - previewH / 2f)
                        .coerceIn(dp(8).toFloat(), (parentH - previewH - dp(8)).toFloat().coerceAtLeast(dp(8).toFloat()))
                    scrubberPreview.y = targetY
                }
                val targetIdx = currentDrawerRows.indexOfFirst { row ->
                    (row is DrawerRow.Header && row.letter == ch) ||
                        (row is DrawerRow.App && row.entry.label.trim().firstOrNull()?.uppercaseChar() == ch)
                }
                if (targetIdx >= 0) {
                    (appListView.layoutManager as? LinearLayoutManager)
                        ?.scrollToPositionWithOffset(targetIdx, 0)
                }
            },
            onUp = {
                scrubberPreview.visibility = View.GONE
            }
        )
    }

    private fun setupDrawer() {
        drawerAdapter = AppListAdapter(
            iconManager = iconManager,
            scope = scope,
            onClickApp = { app ->
                Haptics.tick(appListView)
                toggleDrawer(false)
                launchAppEntry(app)
            },
            onLongClickApp = { app ->
                Haptics.longPress(appListView)
                openAppActions(app, fromDrawer = true)
            },
            onClickCalc = { result ->
                Haptics.confirm(appListView)
                val cm = getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("Apertura Calc", result))
                Toast.makeText(this, "скопировано: $result", Toast.LENGTH_SHORT).show()
            },
            onClickAskAi = { query ->
                Haptics.confirm(appListView)
                toggleDrawer(false)
                openAiPage(initialPrompt = query)
            },
            onClickSearchWeb = { query ->
                Haptics.confirm(appListView)
                toggleDrawer(false)
                runCatching {
                    val url = "https://www.google.com/search?q=${Uri.encode(query)}"
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        )
        appListView.layoutManager = LinearLayoutManager(this)
        appListView.adapter = drawerAdapter
        val initCfg = store.getAppearance()
        val initPal = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), initCfg)
        applyDrawerTheme(initCfg, initPal)
        submitDrawerList("", initCfg, initPal)

        btnClearSearch.setOnClickListener {
            Haptics.tick(it)
            searchInput.setText("")
        }
        btnCloseDrawer.setOnClickListener {
            Haptics.tick(it)
            toggleDrawer(false)
        }

        searchInput.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        searchInput.defaultFocusHighlightEnabled = false
        searchInput.imeOptions = EditorInfo.IME_ACTION_GO or
            EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_FLAG_NO_FULLSCREEN

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString() ?: ""
                val hasQuery = query.isNotBlank()
                btnClearSearch.visibility = if (hasQuery) View.VISIBLE else View.GONE
                alphabetScrubber.visibility = if (hasQuery) View.GONE else View.VISIBLE

                val appCfg = store.getAppearance()
                val pal = WallpaperThemeEngine.resolvePalette(this@MainActivity, store.getWallpaperConfig(), appCfg)
                val matchedApps = submitDrawerList(query, appCfg, pal)
                if (appCfg.autoLaunchSingle && hasQuery && matchedApps.size == 1) {
                    val only = matchedApps.first()
                    toggleDrawer(false)
                    appRepo.launch(only.packageName, only.activityName, only.userSerial)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                val firstApp = currentDrawerRows.firstOrNull { it is DrawerRow.App } as? DrawerRow.App
                if (firstApp != null) {
                    toggleDrawer(false)
                    appRepo.launch(firstApp.entry.packageName, firstApp.entry.activityName, firstApp.entry.userSerial)
                } else {
                    val q = searchInput.text.toString().trim()
                    if (q.isNotEmpty()) {
                        toggleDrawer(false)
                        openAiPage(initialPrompt = q)
                    }
                }
                true
            } else false
        }
    }

    private fun toggleDrawer(open: Boolean, forceKeyboard: Boolean = false) {
        if (drawerOpen == open) return
        drawerOpen = open
        val height = resources.displayMetrics.heightPixels.toFloat()
        if (open) {
            Haptics.tick(viewPager)
            syncBackdropBlur()
            searchInput.setText("")
            val appCfg = store.getAppearance()
            val pal = WallpaperThemeEngine.resolvePalette(this, store.getWallpaperConfig(), appCfg)
            applyDrawerTheme(appCfg, pal)
            submitDrawerList("", appCfg, pal)
            appDrawer.visibility = View.VISIBLE
            appDrawer.translationY = height * 0.18f
            appDrawer.alpha = 0f
            appDrawer.animate().alpha(1f).setDuration(180).start()
            SpringAnimation(appDrawer, DynamicAnimation.TRANSLATION_Y, 0f).apply {
                spring = SpringForce(0f)
                    .setStiffness(SpringForce.STIFFNESS_LOW)
                    .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY)
                start()
            }
            if (appCfg.autoOpenKeyboard || forceKeyboard) {
                searchInput.post {
                    searchInput.requestFocus()
                    getSystemService(InputMethodManager::class.java)
                        ?.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
                }
            }
        } else {
            syncBackdropBlur()
            getSystemService(InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(searchInput.windowToken, 0)
            appDrawer.animate()
                .alpha(0f)
                .translationY(height * 0.14f)
                .setDuration(160)
                .withEndAction { appDrawer.visibility = View.GONE }
                .start()
        }
    }

    /** Default Home page: up to 4 adaptive mini-widgets on top + pinned apps list at bottom. */
    @SuppressLint("ClickableViewAccessibility")
    private fun buildHomePage(
        miniWidgets: List<WidgetItem>,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        pinnedLabelViews.clear()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(20), safeTopPx + dp(10), dp(20), safeBottomPx + dp(18))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val isVerticalPaging = appearance.scrollDirection == ScrollDirection.VERTICAL

        val gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (editingWidgetId != null) {
                    clearWidgetEditMode()
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                Haptics.longPress(root)
                openCommandMenu()
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (appearance.doubleTapAction != DoubleTapAction.NONE) {
                    Haptics.tick(root)
                    handleDoubleTap(appearance)
                }
                return true
            }
        })
        root.setOnTouchListener { _, ev -> gestureDetector.onTouchEvent(ev) }

        // Top area: 4-column unit grid (1x1..4x4). Row spec has NO vertical weight so WRAP_CONTENT GridLayout never collapses rows to 0px.
        if (miniWidgets.isNotEmpty()) {
            val cols = 4
            val grid = GridLayout(this).apply {
                columnCount = cols
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val totalUnits = miniWidgets.sumOf { it.slotUnits }
            val needsTallerCard = appearance.surfaceStyle != SurfaceStyle.BORDERLESS ||
                miniWidgets.any { it.kind == WidgetKind.PHOTO || it.kind == WidgetKind.HTML_CUSTOM }
            val unitHeight = when {
                totalUnits >= 12 -> dp(if (needsTallerCard) 46 else 40)
                else -> dp(if (needsTallerCard) 56 else 48)
            }
            val gap = dp(4)
            val placements = packGridDimensions(miniWidgets.map { it.effectiveCols to it.effectiveRows }, cols)

            miniWidgets.forEachIndexed { idx, item ->
                val slot = placements[idx]
                val rawCard = renderer.buildView(item)
                val card = if (editingWidgetId == item.id) {
                    wrapTileEditOverlay(rawCard, item, grid, miniWidgets, idx, appearance, palette)
                } else rawCard
                val params = GridLayout.LayoutParams(
                    GridLayout.spec(slot.row, slot.rowSpan),
                    GridLayout.spec(slot.col, slot.colSpan, slot.colSpan.toFloat())
                ).apply {
                    width = 0
                    height = unitHeight * slot.rowSpan + gap * 2 * (slot.rowSpan - 1)
                    setMargins(gap, gap, gap, gap)
                }
                grid.addView(card, params)
            }
            root.addView(grid)
        }

        // Breathing space / configurable center spacer for wallpaper (never crushes pinnedScroll)
        val useCustomSpacer = appearance.homeSpacerEnabled && appearance.homeSpacerHeightPct > 0
        if (useCustomSpacer) {
            val hPx = (resources.displayMetrics.heightPixels * (appearance.homeSpacerHeightPct.coerceIn(5, 45) / 100f)).toInt()
            root.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, hPx)
            })
        } else {
            root.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            })
        }

        // Bottom thumb zone: Pinned apps with instant cached labels on cold start (zero hint flash)
        val pinnedSet = store.getPinnedPackages()
        val cachedLabels = store.getPinnedLabelCache()
        val aliases = store.getAppAliases()
        val pinnedApps: List<AppEntry> = pinnedSet.mapNotNull { key ->
            visibleApps.firstOrNull { it.key == key || it.packageName == key }
                ?: (aliases[key] ?: cachedLabels[key])?.let { lbl ->
                    val (pkg, serial) = AppEntry.parseKey(key)
                    AppEntry(lbl, pkg, "", userSerial = serial, isWorkProfile = serial != 0L)
                }
        }

        val alignGravity = when (appearance.homeAlignment) {
            HomeAlignment.CENTER -> Gravity.CENTER_HORIZONTAL
            HomeAlignment.RIGHT -> Gravity.END
            HomeAlignment.LEFT -> Gravity.START
        }

        val pinnedBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = alignGravity
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        val homeIconTint = if (appearance.appIconUseAccent) palette.accent else palette.inkPrimary
        fun createPinnedAppView(app: AppEntry): TextView {
            val baseText = formatPinnedLabel(app.label, app.packageName, appearance.notificationBadgeStyle, appearance.homeAlignment)
            val tv = TextView(this).apply {
                text = if (app.isWorkProfile) Ds.withWorkBadge(this@MainActivity, baseText, palette.inkPrimary) else baseText
                Ds.applyAppRow(this, appearance, palette.inkPrimary, isHome = true)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL or alignGravity
                setPadding(dp(4), dp(6), dp(4), dp(6))
                if (!palette.isLightBackdrop) {
                    setShadowLayer(8f, 0f, 1.5f, 0x66000000)
                }
                iconManager.attachIcon(this, app, appearance, homeIconTint, scope, sizeDp = 22)
                attachTextPress(nudge = appearance.homeAlignment == HomeAlignment.LEFT && appearance.pinnedColumns == 1)
                setOnClickListener {
                    Haptics.tick(it)
                    launchAppEntry(app)
                }
                setOnLongClickListener {
                    Haptics.longPress(it)
                    openAppActions(app, fromDrawer = false)
                    true
                }
            }
            pinnedLabelViews[app.packageName] = Triple(tv, app.label, app.isWorkProfile)
            return tv
        }

        val folders = store.getFolders()
        fun createFolderView(folder: dev.qualbyy.drdlauncher.data.AppFolder): TextView = TextView(this).apply {
            text = "${folder.name}  /${folder.packages.size}"
            Ds.applyAppRow(this, appearance, palette.inkPrimary, isHome = true)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL or alignGravity
            setPadding(dp(4), dp(6), dp(4), dp(6))
            if (!palette.isLightBackdrop) {
                setShadowLayer(8f, 0f, 1.5f, 0x66000000)
            }
            attachTextPress(nudge = appearance.homeAlignment == HomeAlignment.LEFT && appearance.pinnedColumns == 1)
            setOnClickListener {
                Haptics.tick(it)
                sheetHost.showFolderSheet(
                    store = store,
                    folder = folder,
                    allApps = allApps,
                    iconManager = iconManager,
                    scope = scope,
                    onLaunchApp = { app -> launchAppEntry(app) },
                    onLongClickApp = { app -> openAppActions(app, fromDrawer = false) },
                    onChanged = { refreshHomePageOnly() }
                )
            }
            setOnLongClickListener {
                Haptics.longPress(it)
                sheetHost.showFolderEditorSheet(store, folder, allApps) { refreshHomePageOnly() }
                true
            }
        }

        if (pinnedSet.isEmpty() && folders.isEmpty()) {
            val downHint = if (appearance.swipeDownAction == SwipeDownAction.NOTIFICATIONS) "шторка" else "меню"
            pinnedBox.addView(TextView(this).apply {
                text = if (isVerticalPaging) "→ приложения  ·  ← меню  ·  2× ai" else "↑ приложения  ·  ↓ $downHint  ·  2× ai"
                Ds.applyMicro(this, appearance, palette.inkMuted)
                gravity = alignGravity
            })
        } else {
            val itemViews = buildList<View> {
                folders.forEach { add(createFolderView(it)) }
                pinnedApps.forEach { add(createPinnedAppView(it)) }
            }
            if (appearance.pinnedColumns == 2) {
                val pinnedGrid = GridLayout(this).apply {
                    columnCount = 2
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                itemViews.forEachIndexed { idx, v ->
                    val params = GridLayout.LayoutParams(
                        GridLayout.spec(idx / 2),
                        GridLayout.spec(idx % 2, 1f)
                    ).apply {
                        width = 0
                        height = ViewGroup.LayoutParams.WRAP_CONTENT
                        marginEnd = if (idx % 2 == 0) dp(8) else 0
                    }
                    pinnedGrid.addView(v, params)
                }
                pinnedBox.addView(pinnedGrid)
            } else {
                itemViews.forEach { pinnedBox.addView(it) }
            }
        }

        val maxPinnedHeight = (resources.displayMetrics.heightPixels * 0.48f).toInt()
        val pinnedTouchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        val pinnedScroll = object : ScrollView(this) {
            private var downX = 0f
            private var downY = 0f

            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                if (useCustomSpacer) {
                    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                } else {
                    val capped = MeasureSpec.makeMeasureSpec(maxPinnedHeight, MeasureSpec.AT_MOST)
                    super.onMeasure(widthMeasureSpec, capped)
                }
            }

            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                val canScroll = canScrollVertically(1) || canScrollVertically(-1)
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = ev.x
                        downY = ev.y
                        if (canScroll) {
                            parent?.requestDisallowInterceptTouchEvent(true)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = abs(ev.x - downX)
                        val dy = ev.y - downY
                        val absDy = abs(dy)
                        if (dx > pinnedTouchSlop && dx > absDy * 1.2f) {
                            parent?.requestDisallowInterceptTouchEvent(false)
                        } else if (absDy > pinnedTouchSlop && canScroll) {
                            val dir = if (dy < 0f) 1 else -1
                            parent?.requestDisallowInterceptTouchEvent(canScrollVertically(dir))
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = useCustomSpacer
            layoutParams = if (useCustomSpacer) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            } else {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            addView(
                pinnedBox,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    if (useCustomSpacer) Gravity.BOTTOM else Gravity.TOP
                )
            )
        }
        root.addView(pinnedScroll)
        return root
    }

    /** Dedicated clean scrollable widget board page for WidgetPlacement.BOARD items. */
    private fun buildBoardPage(
        boardWidgets: List<WidgetItem>,
        appearance: AppearanceConfig,
        palette: ResolvedPalette
    ): View {
        val boardTouchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        val scroll = object : ScrollView(this) {
            private var downX = 0f
            private var downY = 0f

            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                val canScroll = canScrollVertically(1) || canScrollVertically(-1)
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = ev.x
                        downY = ev.y
                        if (canScroll) {
                            parent?.requestDisallowInterceptTouchEvent(true)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = abs(ev.x - downX)
                        val dy = ev.y - downY
                        val absDy = abs(dy)
                        if (dx > boardTouchSlop && dx > absDy * 1.2f) {
                            parent?.requestDisallowInterceptTouchEvent(false)
                        } else if (absDy > boardTouchSlop && canScroll) {
                            val dir = if (dy < 0f) 1 else -1
                            parent?.requestDisallowInterceptTouchEvent(canScrollVertically(dir))
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), safeTopPx + dp(14), dp(18), safeBottomPx + dp(28))
            setOnClickListener {
                if (editingWidgetId != null) clearWidgetEditMode()
            }
            setOnLongClickListener {
                Haptics.longPress(it)
                openCommandMenu()
                true
            }
        }
        val cols = appearance.boardColumns.coerceIn(2, 6)
        val grid = GridLayout(this).apply {
            columnCount = cols
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val unitHeight = dp((appearance.boardCardHeightDp.coerceIn(48, 220) / 2).coerceAtLeast(32))
        val gap = dp(appearance.boardGapDp.coerceIn(0, 16))
        val placements = packGridDimensions(boardWidgets.map { it.effectiveCols to it.effectiveRows }, cols)

        boardWidgets.forEachIndexed { idx, item ->
            val slot = placements[idx]
            val rawCard = renderer.buildView(item)
            val card = if (editingWidgetId == item.id) {
                wrapTileEditOverlay(rawCard, item, grid, boardWidgets, idx, appearance, palette)
            } else rawCard
            val params = GridLayout.LayoutParams(
                GridLayout.spec(slot.row, slot.rowSpan),
                GridLayout.spec(slot.col, slot.colSpan, slot.colSpan.toFloat())
            ).apply {
                width = 0
                height = unitHeight * slot.rowSpan + gap * 2 * (slot.rowSpan - 1)
                setMargins(gap, gap, gap, gap)
            }
            grid.addView(card, params)
        }
        wrap.addView(grid)
        scroll.addView(wrap)
        return scroll
    }

    private inner class PagesAdapter(
        private var miniWidgets: List<WidgetItem>,
        private val boardWidgets: List<WidgetItem>,
        private val fullWidgets: List<WidgetItem>,
        private var appearance: AppearanceConfig,
        private var palette: ResolvedPalette
    ) : RecyclerView.Adapter<PagesAdapter.PageHolder>() {

        private val hasBoard: Boolean = boardWidgets.isNotEmpty()

        fun updateHome(
            newMini: List<WidgetItem>,
            newAppearance: AppearanceConfig,
            newPalette: ResolvedPalette
        ) {
            miniWidgets = newMini
            appearance = newAppearance
            palette = newPalette
        }

        inner class PageHolder(val container: FrameLayout) : RecyclerView.ViewHolder(container)

        override fun getItemCount(): Int = 1 + (if (hasBoard) 1 else 0) + fullWidgets.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
            val frame = FrameLayout(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            return PageHolder(frame)
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            renderer.destroyWebViews(holder.container)
            holder.container.removeAllViews()
            val boardOffset = if (hasBoard) 1 else 0
            val pageView = when {
                position == 0 -> buildHomePage(miniWidgets, appearance, palette)
                hasBoard && position == 1 -> buildBoardPage(boardWidgets, appearance, palette)
                else -> renderer.buildView(fullWidgets[position - 1 - boardOffset])
            }
            holder.container.addView(
                pageView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        override fun onViewRecycled(holder: PageHolder) {
            renderer.destroyWebViews(holder.container)
            holder.container.removeAllViews()
        }
    }

    private sealed class DrawerRow {
        data class Calc(val expr: String, val result: String) : DrawerRow()
        data class Header(val letter: Char) : DrawerRow()
        data class App(val entry: AppEntry) : DrawerRow()
        data class AskAi(val query: String) : DrawerRow()
        data class SearchWeb(val query: String) : DrawerRow()
    }

    private class AppListAdapter(
        private val iconManager: AppIconManager,
        private val scope: CoroutineScope,
        private val onClickApp: (AppEntry) -> Unit,
        private val onLongClickApp: (AppEntry) -> Unit,
        private val onClickCalc: (String) -> Unit,
        private val onClickAskAi: (String) -> Unit,
        private val onClickSearchWeb: (String) -> Unit
    ) : RecyclerView.Adapter<AppListAdapter.VH>() {

        private var rows: List<DrawerRow> = emptyList()
        private var pinned: Set<String> = emptySet()
        private var appearance: AppearanceConfig = AppearanceConfig()
        private var cachedInkColor: Int = 0xFFF6F6F3.toInt()
        private var cachedMutedColor: Int = 0x72F6F6F3
        private var cachedAccentColor: Int = 0xFFF6F6F3.toInt()

        fun submit(
            list: List<DrawerRow>,
            pinnedPackages: Set<String>,
            cfg: AppearanceConfig,
            palette: ResolvedPalette
        ) {
            rows = list
            pinned = pinnedPackages
            appearance = cfg
            cachedInkColor = palette.sheetInk
            cachedMutedColor = palette.sheetInkMuted
            cachedAccentColor = palette.accent
            notifyDataSetChanged()
        }

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int = when (rows[position]) {
            is DrawerRow.Header -> 0
            is DrawerRow.App -> 1
            is DrawerRow.Calc -> 2
            is DrawerRow.AskAi -> 3
            is DrawerRow.SearchWeb -> 4
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val tv = TextView(parent.context).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL
                if (viewType != 0) attachTextPress()
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            return VH(tv)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val tv = holder.textView
            val ctx = tv.context
            when (val row = rows[position]) {
                is DrawerRow.Header -> {
                    tv.setCompoundDrawablesRelative(null, null, null, null)
                    tv.text = row.letter.toString()
                    Ds.applyKicker(tv, appearance, cachedAccentColor)
                    tv.minHeight = 0
                    tv.setPadding(0, Ds.dp(ctx, 14), 0, Ds.dp(ctx, 2))
                    tv.setOnClickListener(null)
                    tv.setOnLongClickListener(null)
                }
                is DrawerRow.App -> {
                    val app = row.entry
                    Ds.applyAppRow(tv, appearance, cachedInkColor)
                    tv.setPadding(0, 0, 0, 0)
                    val mark = if (app.key in pinned || app.packageName in pinned) "  ·" else ""
                    val rawLabel = app.label + mark
                    tv.text = if (app.isWorkProfile) Ds.withWorkBadge(ctx, rawLabel, cachedInkColor) else rawLabel
                    val iconTint = if (appearance.appIconUseAccent) cachedAccentColor else cachedInkColor
                    iconManager.attachIcon(tv, app, appearance, iconTint, scope, sizeDp = 20)
                    tv.setOnClickListener { onClickApp(app) }
                    tv.setOnLongClickListener {
                        onLongClickApp(app)
                        true
                    }
                }
                is DrawerRow.Calc -> {
                    tv.setCompoundDrawablesRelative(null, null, null, null)
                    tv.text = "= ${row.result}   (тап — копировать)"
                    Ds.applyTitle(tv, appearance, cachedAccentColor, 20f)
                    tv.minHeight = Ds.dp(ctx, Ds.TOUCH_MIN_DP)
                    tv.setPadding(0, Ds.dp(ctx, 6), 0, Ds.dp(ctx, 10))
                    tv.setOnClickListener { onClickCalc(row.result) }
                    tv.setOnLongClickListener(null)
                }
                is DrawerRow.AskAi -> {
                    tv.setCompoundDrawablesRelative(null, null, null, null)
                    tv.text = "${L10n.askAiPrefix}: «${row.query}»"
                    Ds.applyBody(tv, appearance, cachedMutedColor, 16f)
                    tv.minHeight = Ds.dp(ctx, Ds.TOUCH_MIN_DP)
                    tv.setPadding(0, Ds.dp(ctx, 10), 0, Ds.dp(ctx, 10))
                    tv.setOnClickListener { onClickAskAi(row.query) }
                    tv.setOnLongClickListener(null)
                }
                is DrawerRow.SearchWeb -> {
                    tv.setCompoundDrawablesRelative(null, null, null, null)
                    tv.text = "${L10n.searchWebPrefix}: «${row.query}»"
                    Ds.applyBody(tv, appearance, cachedMutedColor, 16f)
                    tv.minHeight = Ds.dp(ctx, Ds.TOUCH_MIN_DP)
                    tv.setPadding(0, Ds.dp(ctx, 10), 0, Ds.dp(ctx, 10))
                    tv.setOnClickListener { onClickSearchWeb(row.query) }
                    tv.setOnLongClickListener(null)
                }
            }
        }
    }

    data class GridSlot(val row: Int, val col: Int, val colSpan: Int, val rowSpan: Int)

    companion object {
        private const val APPWIDGET_HOST_ID = 1024

        /** 2D bin-packing for GridLayout with arbitrary 1..4 x 1..4 widget spans. */
        fun packGridSlots(spans: List<WidgetSpan>, columns: Int): List<GridSlot> =
            packGridDimensions(spans.map { it.colSpan to it.rowSpan }, columns)

        fun packGridDimensions(dims: List<Pair<Int, Int>>, columns: Int): List<GridSlot> {
            val cols = columns.coerceAtLeast(1)
            val occupied = mutableListOf<BooleanArray>()
            fun ensureRow(r: Int) {
                while (occupied.size <= r) occupied.add(BooleanArray(cols))
            }
            fun canPlace(r: Int, c: Int, w: Int, h: Int): Boolean {
                if (c + w > cols) return false
                for (rr in r until r + h) {
                    ensureRow(rr)
                    for (cc in c until c + w) {
                        if (occupied[rr][cc]) return false
                    }
                }
                return true
            }
            fun mark(r: Int, c: Int, w: Int, h: Int) {
                for (rr in r until r + h) {
                    ensureRow(rr)
                    for (cc in c until c + w) occupied[rr][cc] = true
                }
            }
            return dims.map { (rawW, rawH) ->
                val w = rawW.coerceIn(1, cols)
                val h = rawH.coerceAtLeast(1)
                var placed: GridSlot? = null
                var r = 0
                while (placed == null) {
                    for (c in 0..cols - w) {
                        if (canPlace(r, c, w, h)) {
                            mark(r, c, w, h)
                            placed = GridSlot(r, c, w, h)
                            break
                        }
                    }
                    r++
                }
                placed
            }
        }
    }
}
