package dev.qualbyy.drdlauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.net.Uri
import dev.qualbyy.drdlauncher.widget.WidgetTemplates
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

class LauncherStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("drd_prefs", Context.MODE_PRIVATE)
    private val widgetKvPrefs = appContext.getSharedPreferences("drd_widget_kv", Context.MODE_PRIVATE)
    private val widgetsFile = File(appContext.filesDir, "widgets.json")
    @Volatile
    private var cachedDecryptedApiKey: String? = null

    init {
        if (!prefs.getBoolean("grid_v2_migrated", false)) {
            val editor = prefs.edit().putBoolean("grid_v2_migrated", true)
            if (prefs.contains("board_columns")) {
                val raw = prefs.getInt("board_columns", 4)
                editor.putInt("board_columns", (raw * 2).coerceIn(2, 6))
            }
            editor.apply()
        }
    }

    fun isOnboardingDone(): Boolean = prefs.getBoolean("onboarding_done", false)

    fun setOnboardingDone(done: Boolean) {
        prefs.edit().putBoolean("onboarding_done", done).apply()
    }

    fun getContextMode(): ContextMode =
        runCatching { ContextMode.valueOf(prefs.getString("context_mode", ContextMode.AUTO.name)!!) }
            .getOrDefault(ContextMode.AUTO)

    fun setContextMode(mode: ContextMode) {
        prefs.edit().putString("context_mode", mode.name).apply()
    }

    fun getAppearance(): AppearanceConfig = AppearanceConfig(
        fontProfile = runCatching {
            FontProfile.valueOf(prefs.getString("font_profile", FontProfile.UNBOUNDED.name)!!)
        }.getOrDefault(FontProfile.UNBOUNDED),
        customFontPath = prefs.getString("custom_font_path", "") ?: "",
        surfaceStyle = runCatching {
            SurfaceStyle.valueOf(prefs.getString("surface_style", SurfaceStyle.BORDERLESS.name)!!)
        }.getOrDefault(SurfaceStyle.BORDERLESS),
        contrastMode = runCatching {
            ContrastMode.valueOf(prefs.getString("contrast_mode", ContrastMode.AUTO.name)!!)
        }.getOrDefault(ContrastMode.AUTO),
        scrollDirection = runCatching {
            ScrollDirection.valueOf(prefs.getString("scroll_direction", ScrollDirection.HORIZONTAL.name)!!)
        }.getOrDefault(ScrollDirection.HORIZONTAL),
        homeAlignment = runCatching {
            HomeAlignment.valueOf(prefs.getString("home_alignment", HomeAlignment.LEFT.name)!!)
        }.getOrDefault(HomeAlignment.LEFT),
        autoOpenKeyboard = prefs.getBoolean("auto_open_keyboard", false),
        autoLaunchSingle = prefs.getBoolean("auto_launch_single", false),
        accentPreset = runCatching {
            AccentPreset.valueOf(prefs.getString("accent_preset", AccentPreset.MONO.name)!!)
        }.getOrDefault(AccentPreset.MONO),
        appTextScale = runCatching {
            AppTextScale.valueOf(prefs.getString("app_text_scale", AppTextScale.NORMAL.name)!!)
        }.getOrDefault(AppTextScale.NORMAL),
        blurEnabled = prefs.getBoolean("blur_enabled", true),
        showStatusBar = prefs.getBoolean("show_status_bar", true),
        hapticsEnabled = prefs.getBoolean("haptics_enabled", true),
        hapticStrength = runCatching {
            val saved = prefs.getString("haptic_strength", null)
            if (saved != null) HapticStrength.valueOf(saved)
            else if (prefs.getBoolean("haptics_enabled", true)) HapticStrength.MEDIUM else HapticStrength.OFF
        }.getOrDefault(HapticStrength.MEDIUM),
        searchCalculator = prefs.getBoolean("search_calculator", true),
        doubleTapAction = runCatching {
            DoubleTapAction.valueOf(prefs.getString("double_tap_action", DoubleTapAction.AI.name)!!)
        }.getOrDefault(DoubleTapAction.AI),
        swipeDownAction = runCatching {
            SwipeDownAction.valueOf(prefs.getString("swipe_down_action", SwipeDownAction.MENU.name)!!)
        }.getOrDefault(SwipeDownAction.MENU),
        notificationBadgeStyle = runCatching {
            NotificationBadgeStyle.valueOf(
                prefs.getString("notification_badge_style", NotificationBadgeStyle.OFF.name)!!
            )
        }.getOrDefault(NotificationBadgeStyle.OFF),
        schedulePreset = runCatching {
            SchedulePreset.valueOf(prefs.getString("schedule_preset", SchedulePreset.STANDARD.name)!!)
        }.getOrDefault(SchedulePreset.STANDARD),
        miniWidgetLimit = prefs.getInt("mini_widget_limit", 6).coerceIn(2, 6),
        boardColumns = prefs.getInt("board_columns", 4).coerceIn(2, 6),
        boardCardHeightDp = prefs.getInt("board_card_height_dp", 124).coerceIn(48, 220),
        boardGapDp = prefs.getInt("board_gap_dp", 6).coerceIn(0, 16),
        showBoardAddButton = prefs.getBoolean("show_board_add_button", true),
        pinnedColumns = prefs.getInt("pinned_columns", 1).coerceIn(1, 2),
        language = runCatching {
            AppLanguage.valueOf(prefs.getString("app_language", AppLanguage.SYSTEM.name)!!)
        }.getOrDefault(AppLanguage.SYSTEM),
        homeSpacerEnabled = prefs.getBoolean("home_spacer_enabled", false),
        homeSpacerHeightPct = prefs.getInt("home_spacer_height_pct", 25).coerceIn(0, 60),
        appIconPosition = runCatching {
            AppIconPosition.valueOf(prefs.getString("app_icon_position", AppIconPosition.OFF.name)!!)
        }.getOrDefault(AppIconPosition.OFF),
        appIconMode = AppIconMode.parseLegacy(prefs.getString("app_icon_mode", AppIconMode.ORIGINAL.name)),
        appIconNativeFallbackForced = prefs.getBoolean("app_icon_native_fallback_forced", true),
        appIconForceAllMono = prefs.getBoolean("app_icon_force_all_mono", false),
        appIconOnlinePack = runCatching {
            OnlineIconPack.valueOf(prefs.getString("app_icon_online_pack", OnlineIconPack.LAWNICONS.name)!!)
        }.getOrDefault(OnlineIconPack.LAWNICONS),
        appIconUseAccent = prefs.getBoolean("app_icon_use_accent", false),
        overlayOpacity = prefs.getFloat("overlay_opacity", 0.88f).coerceIn(0.30f, 0.98f)
    )

    fun saveAppearance(config: AppearanceConfig) {
        prefs.edit()
            .putString("font_profile", config.fontProfile.name)
            .putString("custom_font_path", config.customFontPath)
            .putString("surface_style", config.surfaceStyle.name)
            .putString("contrast_mode", config.contrastMode.name)
            .putString("scroll_direction", config.scrollDirection.name)
            .putString("home_alignment", config.homeAlignment.name)
            .putBoolean("auto_open_keyboard", config.autoOpenKeyboard)
            .putBoolean("auto_launch_single", config.autoLaunchSingle)
            .putString("accent_preset", config.accentPreset.name)
            .putString("app_text_scale", config.appTextScale.name)
            .putBoolean("blur_enabled", config.blurEnabled)
            .putBoolean("show_status_bar", config.showStatusBar)
            .putBoolean("haptics_enabled", config.hapticStrength != HapticStrength.OFF)
            .putString("haptic_strength", config.hapticStrength.name)
            .putBoolean("search_calculator", config.searchCalculator)
            .putString("double_tap_action", config.doubleTapAction.name)
            .putString("swipe_down_action", config.swipeDownAction.name)
            .putString("notification_badge_style", config.notificationBadgeStyle.name)
            .putString("schedule_preset", config.schedulePreset.name)
            .putInt("mini_widget_limit", config.miniWidgetLimit.coerceIn(2, 6))
            .putInt("board_columns", config.boardColumns.coerceIn(2, 6))
            .putBoolean("grid_v2_migrated", true)
            .putInt("board_card_height_dp", config.boardCardHeightDp.coerceIn(48, 220))
            .putInt("board_gap_dp", config.boardGapDp.coerceIn(0, 16))
            .putBoolean("show_board_add_button", config.showBoardAddButton)
            .putInt("pinned_columns", config.pinnedColumns.coerceIn(1, 2))
            .putString("app_language", config.language.name)
            .putBoolean("home_spacer_enabled", config.homeSpacerEnabled)
            .putInt("home_spacer_height_pct", config.homeSpacerHeightPct.coerceIn(0, 60))
            .putString("app_icon_position", config.appIconPosition.name)
            .putString("app_icon_mode", config.appIconMode.name)
            .putBoolean("app_icon_native_fallback_forced", config.appIconNativeFallbackForced)
            .putBoolean("app_icon_force_all_mono", config.appIconForceAllMono)
            .putString("app_icon_online_pack", config.appIconOnlinePack.name)
            .putBoolean("app_icon_use_accent", config.appIconUseAccent)
            .putFloat("overlay_opacity", config.overlayOpacity.coerceIn(0.30f, 0.98f))
            .apply()
    }

    fun getWallpaperConfig(): WallpaperConfig = WallpaperConfig(
        customImagePath = prefs.getString("wallpaper_path", "") ?: "",
        scrimAlpha = prefs.getFloat("wallpaper_scrim", 0.28f).coerceIn(0f, 0.85f)
    )

    fun saveWallpaperConfig(config: WallpaperConfig) {
        val oldPath = prefs.getString("wallpaper_path", "") ?: ""
        if (oldPath.isNotBlank() && oldPath != config.customImagePath) {
            runCatching { File(oldPath).delete() }
        }
        prefs.edit()
            .putString("wallpaper_path", config.customImagePath)
            .putFloat("wallpaper_scrim", config.scrimAlpha.coerceIn(0f, 0.85f))
            .apply()
    }

    /**
     * Decodes a picked photo via ImageDecoder (preserving EXIF orientation),
     * downscales max dimension to 1440px to prevent OOM, and saves as JPEG in app filesDir.
     */
    fun importImage(uri: Uri, namePrefix: String): String? = runCatching {
        val dir = File(appContext.filesDir, "images").apply { mkdirs() }
        val source = ImageDecoder.createSource(appContext.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxDim = max(info.size.width, info.size.height)
            if (maxDim > 1440) {
                val scale = 1440f / maxDim.toFloat()
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
        val outFile = File(dir, "${namePrefix}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        bitmap.recycle()
        outFile.absolutePath
    }.getOrNull()

    /** Duplicates an existing stored image file so widget copies never share/delete each other's image. */
    fun duplicateImageFile(sourcePath: String, namePrefix: String = "widget"): String? = runCatching {
        val src = File(sourcePath)
        if (!src.exists()) return null
        val dir = File(appContext.filesDir, "images").apply { mkdirs() }
        val ext = src.extension.ifBlank { "jpg" }
        val dst = File(dir, "${namePrefix}_${System.currentTimeMillis()}.$ext")
        src.copyTo(dst, overwrite = true)
        dst.absolutePath
    }.getOrNull()

    /** Imports a custom app icon preserving alpha transparency as 256px max PNG. */
    fun importIconPng(uri: Uri, namePrefix: String): String? = runCatching {
        val dir = File(appContext.filesDir, "app_icons").apply { mkdirs() }
        val source = ImageDecoder.createSource(appContext.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxDim = max(info.size.width, info.size.height)
            if (maxDim > 256) {
                val scale = 256f / maxDim.toFloat()
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
        val safePrefix = namePrefix.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40)
        val outFile = File(dir, "${safePrefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()
        outFile.absolutePath
    }.getOrNull()

    fun getAppIconOverrides(): Map<String, AppIconOverride> {
        val raw = prefs.getString("app_icon_overrides", "{}") ?: "{}"
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    val child = obj.optJSONObject(key) ?: return@forEach
                    put(key, AppIconOverride.fromJson(child))
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun setAppIconOverride(appKey: String, override: AppIconOverride?) {
        val obj = runCatching { JSONObject(prefs.getString("app_icon_overrides", "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        val prevPath = obj.optJSONObject(appKey)?.optString("customPath", "").orEmpty()
        if (override == null || (override.mode == AppIconOverrideMode.INHERIT && override.customPath.isBlank())) {
            obj.remove(appKey)
            if (prevPath.isNotBlank()) runCatching { File(prevPath).delete() }
        } else {
            if (prevPath.isNotBlank() && prevPath != override.customPath) {
                runCatching { File(prevPath).delete() }
            }
            obj.put(appKey, override.toJson())
        }
        prefs.edit().putString("app_icon_overrides", obj.toString()).apply()
    }

    fun getPinnedShortcuts(): List<PinnedShortcutEntry> {
        val raw = prefs.getString("pinned_shortcuts", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { PinnedShortcutEntry.fromJson(arr.getJSONObject(it)) }
                .filter { it.id.isNotBlank() && it.packageName.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun addPinnedShortcut(entry: PinnedShortcutEntry) {
        val list = getPinnedShortcuts().filterNot { it.key == entry.key } + entry
        val arr = JSONArray().apply { list.forEach { put(it.toJson()) } }
        prefs.edit().putString("pinned_shortcuts", arr.toString()).apply()
    }

    fun removePinnedShortcut(key: String) {
        val current = getPinnedShortcuts()
        current.firstOrNull { it.key == key }?.iconPath?.takeIf { it.isNotBlank() }?.let {
            runCatching { File(it).delete() }
        }
        val next = current.filterNot { it.key == key }
        val arr = JSONArray().apply { next.forEach { put(it.toJson()) } }
        prefs.edit().putString("pinned_shortcuts", arr.toString()).apply()
    }

    /** Imports a user-supplied .ttf/.otf font (e.g., Lytkin) into private app storage. */
    fun importFont(uri: Uri): String? = runCatching {
        val dir = File(appContext.filesDir, "fonts").apply { mkdirs() }
        val outFile = File(dir, "custom_${System.currentTimeMillis()}.ttf")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        } ?: return null
        if (outFile.length() < 1024L) {
            outFile.delete()
            return null
        }
        // Validate Skia can parse the font and clean up older custom font files
        Typeface.createFromFile(outFile)
        dir.listFiles()?.forEach { f ->
            if (f.absolutePath != outFile.absolutePath) f.delete()
        }
        outFile.absolutePath
    }.getOrNull()

    fun getPinnedPackages(): List<String> {
        val raw = prefs.getString("pinned_apps", "") ?: ""
        return raw.split(",").filter { it.isNotBlank() }
    }

    fun getPinnedLabelCache(): Map<String, String> {
        val raw = prefs.getString("pinned_labels_cache", "{}") ?: "{}"
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { k ->
                    val v = obj.optString(k, "").trim()
                    if (v.isNotEmpty()) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun savePinnedLabelCache(labels: Map<String, String>) {
        prefs.edit().putString("pinned_labels_cache", JSONObject(labels).toString()).apply()
    }

    fun setPinnedPackages(packages: List<String>) {
        prefs.edit().putString("pinned_apps", packages.distinct().joinToString(",")).apply()
    }

    fun getFolders(): List<AppFolder> {
        val raw = prefs.getString("app_folders", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { AppFolder.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun saveFolders(folders: List<AppFolder>) {
        val arr = JSONArray()
        folders.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("app_folders", arr.toString()).apply()
    }

    fun upsertFolder(folder: AppFolder) {
        val list = getFolders().toMutableList()
        val idx = list.indexOfFirst { it.id == folder.id }
        if (idx >= 0) list[idx] = folder else list.add(folder)
        saveFolders(list)
    }

    fun deleteFolder(id: String) {
        saveFolders(getFolders().filterNot { it.id == id })
    }

    fun togglePin(packageName: String): Boolean {
        val current = getPinnedPackages().toMutableList()
        val pinned = if (packageName in current) {
            current.remove(packageName)
            false
        } else {
            current.add(packageName)
            true
        }
        setPinnedPackages(current)
        return pinned
    }

    fun getAppAliases(): Map<String, String> {
        val raw = prefs.getString("app_aliases", "{}") ?: "{}"
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    val v = obj.optString(key, "").trim()
                    if (v.isNotEmpty()) put(key, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun setAppAlias(packageName: String, alias: String) {
        val obj = runCatching { JSONObject(prefs.getString("app_aliases", "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        val trimmed = alias.trim()
        if (trimmed.isEmpty()) obj.remove(packageName) else obj.put(packageName, trimmed)
        prefs.edit().putString("app_aliases", obj.toString()).apply()
    }

    fun getHiddenPackages(): Set<String> {
        val raw = prefs.getString("hidden_apps", "") ?: ""
        return raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    fun toggleHidden(packageName: String): Boolean {
        val current = getHiddenPackages().toMutableSet()
        val hidden = if (packageName in current) {
            current.remove(packageName)
            false
        } else {
            current.add(packageName)
            true
        }
        prefs.edit().putString("hidden_apps", current.joinToString(",")).apply()
        if (hidden) {
            setPinnedPackages(getPinnedPackages().filterNot { it == packageName })
        }
        return hidden
    }

    fun unhideAll() {
        prefs.edit().remove("hidden_apps").apply()
    }

    fun getAiConfig(): AiConfig {
        val key = cachedDecryptedApiKey ?: KeystoreCrypto.decrypt(
            prefs.getString("ai_api_key_enc", "") ?: ""
        ).also { cachedDecryptedApiKey = it }
        val savedPrompt = prefs.getString("ai_system_prompt", null)
        val effectivePrompt = when {
            savedPrompt.isNullOrBlank() || savedPrompt == AiConfig.LEGACY_SYSTEM_PROMPT ->
                AiConfig.DEFAULT_SYSTEM_PROMPT
            else -> savedPrompt
        }
        return AiConfig(
            baseUrl = prefs.getString("ai_base_url", "https://openrouter.ai/api/v1") ?: "https://openrouter.ai/api/v1",
            apiKey = key,
            model = prefs.getString("ai_model", "openai/gpt-4o-mini") ?: "openai/gpt-4o-mini",
            systemPrompt = effectivePrompt,
            iconPreset = runCatching {
                AiIconPreset.valueOf(prefs.getString("ai_icon_preset", AiIconPreset.AUTO.name)!!)
            }.getOrDefault(AiIconPreset.AUTO),
            customIconPath = prefs.getString("ai_custom_icon_path", "") ?: ""
        )
    }

    fun saveAiConfig(config: AiConfig) {
        val cleanKey = config.apiKey.trim()
        val oldIcon = prefs.getString("ai_custom_icon_path", "") ?: ""
        if (oldIcon.isNotBlank() && oldIcon != config.customIconPath) {
            runCatching { File(oldIcon).delete() }
        }
        cachedDecryptedApiKey = cleanKey
        val encryptedKey = if (cleanKey.isEmpty()) {
            ""
        } else {
            val enc = KeystoreCrypto.encrypt(cleanKey)
            enc.ifEmpty { prefs.getString("ai_api_key_enc", "") ?: "" }
        }
        prefs.edit()
            .putString("ai_base_url", config.baseUrl.trim().trimEnd('/'))
            .putString("ai_api_key_enc", encryptedKey)
            .putString("ai_model", config.model.trim())
            .putString("ai_system_prompt", config.systemPrompt.trim())
            .putString("ai_icon_preset", config.iconPreset.name)
            .putString("ai_custom_icon_path", config.customIconPath)
            .apply()
    }

    fun getWidgets(): List<WidgetItem> {
        if (!widgetsFile.exists()) {
            val defaults = defaultWidgets()
            saveWidgets(defaults)
            return defaults
        }
        return runCatching {
            val arr = JSONArray(widgetsFile.readText())
            List(arr.length()) { idx -> WidgetItem.fromJson(arr.getJSONObject(idx)) }
        }.getOrElse {
            runCatching {
                if (widgetsFile.exists() && widgetsFile.length() > 0L) {
                    widgetsFile.copyTo(File(appContext.filesDir, "widgets.json.corrupt"), overwrite = true)
                }
            }
            defaultWidgets()
        }
    }

    fun saveWidgets(widgets: List<WidgetItem>) {
        val arr = JSONArray()
        widgets.forEach { arr.put(it.toJson()) }
        val content = arr.toString(2)
        val tmp = File(appContext.filesDir, "widgets.json.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(widgetsFile)) {
            widgetsFile.writeText(content)
            tmp.delete()
        }
    }

    fun upsertWidget(item: WidgetItem) {
        val list = getWidgets().toMutableList()
        val index = list.indexOfFirst { it.id == item.id }
        if (index >= 0) {
            val oldPath = list[index].imagePath
            if (oldPath.isNotBlank() && oldPath != item.imagePath) {
                runCatching { File(oldPath).delete() }
            }
            list[index] = item
        } else {
            list.add(item)
        }
        saveWidgets(list)
    }

    fun deleteWidget(id: String) {
        val current = getWidgets()
        current.firstOrNull { it.id == id }?.imagePath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching { File(path).delete() }
        }
        clearWidgetKv(id)
        clearTimerState(id)
        saveWidgets(current.filterNot { it.id == id })
    }

    fun resetDefaultWidgets() {
        getWidgets().forEach { w ->
            w.imagePath.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
            clearWidgetKv(w.id)
            clearTimerState(w.id)
        }
        saveWidgets(defaultWidgets())
    }

    fun getTimerState(widgetId: String): TimerState = TimerState(
        endTimeMs = prefs.getLong("timer_end_$widgetId", 0L),
        pausedRemainingMs = prefs.getLong("timer_rem_$widgetId", 0L),
        isRunning = prefs.getBoolean("timer_run_$widgetId", false)
    )

    fun saveTimerState(widgetId: String, state: TimerState) {
        prefs.edit()
            .putLong("timer_end_$widgetId", state.endTimeMs)
            .putLong("timer_rem_$widgetId", state.pausedRemainingMs)
            .putBoolean("timer_run_$widgetId", state.isRunning)
            .apply()
    }

    fun clearTimerState(widgetId: String) {
        prefs.edit()
            .remove("timer_end_$widgetId")
            .remove("timer_rem_$widgetId")
            .remove("timer_run_$widgetId")
            .apply()
    }

    fun movePinned(packageName: String, delta: Int): Boolean {
        val list = getPinnedPackages()
        val idx = list.indexOf(packageName)
        val moved = moveItem(list, idx, delta)
        if (moved == list) return false
        setPinnedPackages(moved)
        return true
    }

    fun reorderPinned(orderedPackages: List<String>) {
        val current = getPinnedPackages()
        val remaining = current.filterNot { it in orderedPackages }
        val next = (orderedPackages.filter { it in current } + remaining).distinct()
        if (next != current) {
            setPinnedPackages(next)
        }
    }

    fun moveWidget(id: String, delta: Int): Boolean {
        val list = getWidgets()
        val moved = moveWidgetInList(list, id, delta)
        if (moved == list) return false
        saveWidgets(moved)
        return true
    }

    fun reorderPlacementGroup(placement: WidgetPlacement, orderedIds: List<String>) {
        val list = getWidgets()
        val reordered = reorderPlacementGroupInList(list, placement, orderedIds)
        if (reordered != list) {
            saveWidgets(reordered)
        }
    }

    fun readTextFromUri(uri: Uri, maxBytes: Int = 512_000): String? = runCatching {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(maxBytes + 1)
            var total = 0
            while (total < buf.size) {
                val read = input.read(buf, total, buf.size - total)
                if (read <= 0) break
                total += read
            }
            if (total > maxBytes) return null
            String(buf, 0, total, Charsets.UTF_8)
        }
    }.getOrNull()

    fun writeTextToUri(uri: Uri, content: String): Boolean = runCatching {
        appContext.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            true
        } ?: false
    }.getOrDefault(false)

    fun exportBackupJson(): String = serializeBackup(
        appearance = getAppearance(),
        mode = getContextMode(),
        pinned = getPinnedPackages(),
        aliases = getAppAliases(),
        hidden = getHiddenPackages(),
        scrimAlpha = getWallpaperConfig().scrimAlpha,
        widgets = getWidgets(),
        aiIconPreset = getAiConfig().iconPreset,
        folders = getFolders()
    )

    fun importBackupJson(raw: String): Result<Unit> = parseBackup(raw).map { payload ->
        val validFontPath = payload.appearance.customFontPath.takeIf { it.isNotBlank() && File(it).exists() } ?: ""
        val safeProfile = if (payload.appearance.fontProfile == FontProfile.CUSTOM && validFontPath.isBlank()) {
            FontProfile.UNBOUNDED
        } else {
            payload.appearance.fontProfile
        }
        val safeAppearance = payload.appearance.copy(
            fontProfile = safeProfile,
            customFontPath = validFontPath
        )
        saveAppearance(safeAppearance)
        setContextMode(payload.mode)
        setPinnedPackages(payload.pinned)
        prefs.edit().putString("app_aliases", JSONObject(payload.aliases).toString()).apply()
        prefs.edit().putString("hidden_apps", payload.hidden.joinToString(",")).apply()
        val curWall = getWallpaperConfig()
        saveWallpaperConfig(curWall.copy(scrimAlpha = payload.scrimAlpha))
        val curAi = getAiConfig()
        val safeAiPreset = if (payload.aiIconPreset == AiIconPreset.CUSTOM && curAi.customIconPath.isBlank()) {
            AiIconPreset.AUTO
        } else {
            payload.aiIconPreset
        }
        saveAiConfig(curAi.copy(iconPreset = safeAiPreset))
        val sanitizedWidgets = payload.widgets.map { w ->
            var next = if (w.imagePath.isNotBlank() && !File(w.imagePath).exists()) w.copy(imagePath = "") else w
            if (next.kind == WidgetKind.SYSTEM_WIDGET && next.appWidgetId >= 0) {
                next = next.copy(appWidgetId = -1)
            }
            next
        }
        val keptImagePaths = sanitizedWidgets.mapNotNull { it.imagePath.takeIf(String::isNotBlank) }.toSet()
        getWidgets().forEach { old ->
            if (old.imagePath.isNotBlank() && old.imagePath !in keptImagePaths) {
                runCatching { File(old.imagePath).delete() }
            }
        }
        saveWidgets(sanitizedWidgets)
        saveFolders(payload.folders)
        setOnboardingDone(true)
    }

    /** Namespaced per-widget key-value store exposed safely to HTML/JS widgets. */
    fun getWidgetKv(widgetId: String, key: String): String =
        widgetKvPrefs.getString("${widgetId}__$key", "") ?: ""

    fun setWidgetKv(widgetId: String, key: String, value: String) {
        widgetKvPrefs.edit().putString("${widgetId}__$key", value).apply()
    }

    private fun clearWidgetKv(widgetId: String) {
        val prefix = "${widgetId}__"
        val editor = widgetKvPrefs.edit()
        widgetKvPrefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }

    private fun defaultWidgets(): List<WidgetItem> = listOf(
        WidgetItem(
            id = "mini_clock",
            title = "Время",
            placement = WidgetPlacement.MINI,
            kind = WidgetKind.CLOCK
        ),
        WidgetItem(
            id = "mini_battery",
            title = "Заряд",
            placement = WidgetPlacement.MINI,
            kind = WidgetKind.BATTERY
        ),
        WidgetItem(
            id = "mini_note",
            title = "Фокус дня",
            placement = WidgetPlacement.MINI,
            kind = WidgetKind.NOTE,
            body = "удерживай — изменить или заменить на фото"
        ),
        WidgetItem(
            id = "mini_timer",
            title = "Таймер",
            placement = WidgetPlacement.MINI,
            kind = WidgetKind.TIMER,
            subtitle = "25"
        ),
        WidgetItem(
            id = "full_ai",
            title = "AI",
            placement = WidgetPlacement.FULLSCREEN,
            kind = WidgetKind.AI_CHAT
        ),
        WidgetItem(
            id = "full_swiss_clock",
            title = "Швейцарские часы",
            placement = WidgetPlacement.FULLSCREEN,
            kind = WidgetKind.HTML_CUSTOM,
            htmlCode = WidgetTemplates.SWISS_CLOCK
        )
    )

    data class BackupPayload(
        val appearance: AppearanceConfig,
        val mode: ContextMode,
        val pinned: List<String>,
        val aliases: Map<String, String>,
        val hidden: Set<String>,
        val scrimAlpha: Float,
        val widgets: List<WidgetItem>,
        val aiIconPreset: AiIconPreset = AiIconPreset.AUTO,
        val folders: List<AppFolder> = emptyList()
    )

    companion object {
        val DEFAULT_HTML_WIDGET: String
            get() = WidgetTemplates.SWISS_CLOCK

        fun <T> moveItem(list: List<T>, index: Int, delta: Int): List<T> {
            if (index !in list.indices || delta == 0) return list
            val target = index + delta
            if (target !in list.indices) return list
            return list.toMutableList().apply {
                val item = removeAt(index)
                add(target, item)
            }
        }

        fun moveWidgetInList(widgets: List<WidgetItem>, id: String, delta: Int): List<WidgetItem> {
            val idx = widgets.indexOfFirst { it.id == id }
            if (idx < 0 || delta == 0) return widgets
            val placement = widgets[idx].placement
            val groupIndices = widgets.indices.filter { widgets[it].placement == placement }
            val posInGroup = groupIndices.indexOf(idx)
            val targetPos = posInGroup + delta
            if (targetPos !in groupIndices.indices) return widgets
            val swapWithIdx = groupIndices[targetPos]
            return widgets.toMutableList().apply {
                val tmp = this[idx]
                this[idx] = this[swapWithIdx]
                this[swapWithIdx] = tmp
            }
        }

        fun reorderPlacementGroupInList(
            widgets: List<WidgetItem>,
            placement: WidgetPlacement,
            orderedIds: List<String>
        ): List<WidgetItem> {
            val groupIndices = widgets.indices.filter { widgets[it].placement == placement }
            if (groupIndices.size <= 1) return widgets
            val byId = groupIndices.associate { widgets[it].id to widgets[it] }
            val ordered = buildList {
                orderedIds.forEach { id -> byId[id]?.let(::add) }
                groupIndices.forEach { idx ->
                    val w = widgets[idx]
                    if (w.id !in orderedIds) add(w)
                }
            }
            if (ordered.size != groupIndices.size) return widgets
            return widgets.toMutableList().apply {
                groupIndices.forEachIndexed { pos, listIdx ->
                    this[listIdx] = ordered[pos]
                }
            }
        }

        fun serializeBackup(
            appearance: AppearanceConfig,
            mode: ContextMode,
            pinned: List<String>,
            aliases: Map<String, String>,
            hidden: Set<String>,
            scrimAlpha: Float,
            widgets: List<WidgetItem>,
            aiIconPreset: AiIconPreset = AiIconPreset.AUTO,
            folders: List<AppFolder> = emptyList()
        ): String = JSONObject().apply {
            put("schemaVersion", 1)
            put("app", "Apertura")
            put("contextMode", mode.name)
            put("scrimAlpha", scrimAlpha.toDouble())
            put("aiIconPreset", aiIconPreset.name)
            put("appearance", JSONObject().apply {
                put("fontProfile", appearance.fontProfile.name)
                put("surfaceStyle", appearance.surfaceStyle.name)
                put("contrastMode", appearance.contrastMode.name)
                put("scrollDirection", appearance.scrollDirection.name)
                put("homeAlignment", appearance.homeAlignment.name)
                put("accentPreset", appearance.accentPreset.name)
                put("appTextScale", appearance.appTextScale.name)
                put("blurEnabled", appearance.blurEnabled)
                put("autoOpenKeyboard", appearance.autoOpenKeyboard)
                put("autoLaunchSingle", appearance.autoLaunchSingle)
                put("showStatusBar", appearance.showStatusBar)
                put("hapticsEnabled", appearance.hapticStrength != HapticStrength.OFF)
                put("hapticStrength", appearance.hapticStrength.name)
                put("searchCalculator", appearance.searchCalculator)
                put("doubleTapAction", appearance.doubleTapAction.name)
                put("swipeDownAction", appearance.swipeDownAction.name)
                put("notificationBadgeStyle", appearance.notificationBadgeStyle.name)
                put("schedulePreset", appearance.schedulePreset.name)
                put("miniWidgetLimit", appearance.miniWidgetLimit.coerceIn(2, 6))
                put("boardColumns", appearance.boardColumns.coerceIn(2, 6))
                put("boardCardHeightDp", appearance.boardCardHeightDp.coerceIn(48, 220))
                put("boardGapDp", appearance.boardGapDp.coerceIn(0, 16))
                put("showBoardAddButton", appearance.showBoardAddButton)
                put("pinnedColumns", appearance.pinnedColumns.coerceIn(1, 2))
                put("language", appearance.language.name)
                put("homeSpacerEnabled", appearance.homeSpacerEnabled)
                put("homeSpacerHeightPct", appearance.homeSpacerHeightPct.coerceIn(0, 60))
                put("appIconPosition", appearance.appIconPosition.name)
                put("appIconMode", appearance.appIconMode.name)
                put("appIconNativeFallbackForced", appearance.appIconNativeFallbackForced)
                put("appIconForceAllMono", appearance.appIconForceAllMono)
                put("appIconOnlinePack", appearance.appIconOnlinePack.name)
                put("appIconUseAccent", appearance.appIconUseAccent)
                put("overlayOpacity", appearance.overlayOpacity.coerceIn(0.30f, 0.98f).toDouble())
            })
            put("pinned", JSONArray(pinned))
            put("aliases", JSONObject(aliases))
            put("hidden", JSONArray(hidden.toList()))
            put("widgets", JSONArray().apply { widgets.forEach { put(it.toJson()) } })
            put("folders", JSONArray().apply { folders.forEach { put(it.toJson()) } })
        }.toString(2)

        fun parseBackup(raw: String): Result<BackupPayload> = runCatching {
            val root = JSONObject(raw)
            require(root.optInt("schemaVersion", -1) == 1) { "Неподдерживаемая версия бэкапа" }
            val appObj = root.optJSONObject("appearance") ?: JSONObject()
            val appearance = AppearanceConfig(
                fontProfile = runCatching { FontProfile.valueOf(appObj.optString("fontProfile")) }.getOrDefault(FontProfile.UNBOUNDED),
                surfaceStyle = runCatching { SurfaceStyle.valueOf(appObj.optString("surfaceStyle")) }.getOrDefault(SurfaceStyle.BORDERLESS),
                contrastMode = runCatching { ContrastMode.valueOf(appObj.optString("contrastMode")) }.getOrDefault(ContrastMode.AUTO),
                scrollDirection = runCatching { ScrollDirection.valueOf(appObj.optString("scrollDirection")) }.getOrDefault(ScrollDirection.HORIZONTAL),
                homeAlignment = runCatching { HomeAlignment.valueOf(appObj.optString("homeAlignment")) }.getOrDefault(HomeAlignment.LEFT),
                accentPreset = runCatching { AccentPreset.valueOf(appObj.optString("accentPreset")) }.getOrDefault(AccentPreset.MONO),
                appTextScale = runCatching { AppTextScale.valueOf(appObj.optString("appTextScale")) }.getOrDefault(AppTextScale.NORMAL),
                blurEnabled = appObj.optBoolean("blurEnabled", true),
                autoOpenKeyboard = appObj.optBoolean("autoOpenKeyboard", false),
                autoLaunchSingle = appObj.optBoolean("autoLaunchSingle", false),
                showStatusBar = appObj.optBoolean("showStatusBar", true),
                hapticsEnabled = appObj.optBoolean("hapticsEnabled", true),
                hapticStrength = runCatching {
                    val s = appObj.optString("hapticStrength", "")
                    if (s.isNotBlank()) HapticStrength.valueOf(s)
                    else if (appObj.optBoolean("hapticsEnabled", true)) HapticStrength.MEDIUM else HapticStrength.OFF
                }.getOrDefault(HapticStrength.MEDIUM),
                searchCalculator = appObj.optBoolean("searchCalculator", true),
                doubleTapAction = runCatching { DoubleTapAction.valueOf(appObj.optString("doubleTapAction")) }
                    .getOrDefault(DoubleTapAction.AI),
                swipeDownAction = runCatching { SwipeDownAction.valueOf(appObj.optString("swipeDownAction")) }
                    .getOrDefault(SwipeDownAction.MENU),
                notificationBadgeStyle = runCatching {
                    NotificationBadgeStyle.valueOf(appObj.optString("notificationBadgeStyle"))
                }.getOrDefault(NotificationBadgeStyle.OFF),
                schedulePreset = runCatching { SchedulePreset.valueOf(appObj.optString("schedulePreset")) }
                    .getOrDefault(SchedulePreset.STANDARD),
                miniWidgetLimit = appObj.optInt("miniWidgetLimit", 6).coerceIn(2, 6),
                boardColumns = appObj.optInt("boardColumns", 4).coerceIn(2, 6),
                boardCardHeightDp = appObj.optInt("boardCardHeightDp", 124).coerceIn(48, 220),
                boardGapDp = appObj.optInt("boardGapDp", 6).coerceIn(0, 16),
                showBoardAddButton = appObj.optBoolean("showBoardAddButton", true),
                pinnedColumns = appObj.optInt("pinnedColumns", 1).coerceIn(1, 2),
                language = runCatching { AppLanguage.valueOf(appObj.optString("language")) }
                    .getOrDefault(AppLanguage.SYSTEM),
                homeSpacerEnabled = appObj.optBoolean("homeSpacerEnabled", false),
                homeSpacerHeightPct = appObj.optInt("homeSpacerHeightPct", 25).coerceIn(0, 60),
                appIconPosition = runCatching { AppIconPosition.valueOf(appObj.optString("appIconPosition")) }
                    .getOrDefault(AppIconPosition.OFF),
                appIconMode = AppIconMode.parseLegacy(appObj.optString("appIconMode")),
                appIconNativeFallbackForced = appObj.optBoolean("appIconNativeFallbackForced", true),
                appIconForceAllMono = appObj.optBoolean("appIconForceAllMono", false),
                appIconOnlinePack = runCatching { OnlineIconPack.valueOf(appObj.optString("appIconOnlinePack")) }
                    .getOrDefault(OnlineIconPack.LAWNICONS),
                appIconUseAccent = appObj.optBoolean("appIconUseAccent", false),
                overlayOpacity = appObj.optDouble("overlayOpacity", 0.88).toFloat().coerceIn(0.30f, 0.98f)
            )
            val mode = runCatching { ContextMode.valueOf(root.optString("contextMode")) }.getOrDefault(ContextMode.AUTO)
            val pinnedArr = root.optJSONArray("pinned") ?: JSONArray()
            val pinned = List(pinnedArr.length()) { pinnedArr.getString(it) }.filter { it.isNotBlank() }
            val aliasObj = root.optJSONObject("aliases") ?: JSONObject()
            val aliases = buildMap {
                aliasObj.keys().forEach { k ->
                    val v = aliasObj.optString(k, "").trim()
                    if (v.isNotEmpty()) put(k, v)
                }
            }
            val hiddenArr = root.optJSONArray("hidden") ?: JSONArray()
            val hidden = buildSet {
                for (i in 0 until hiddenArr.length()) {
                    hiddenArr.optString(i, "").takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val wArr = root.optJSONArray("widgets") ?: JSONArray()
            val widgets = List(wArr.length()) { WidgetItem.fromJson(wArr.getJSONObject(it)) }
            val scrim = root.optDouble("scrimAlpha", 0.28).toFloat().coerceIn(0f, 0.85f)
            val aiPreset = runCatching { AiIconPreset.valueOf(root.optString("aiIconPreset")) }
                .getOrDefault(AiIconPreset.AUTO)
            val fArr = root.optJSONArray("folders") ?: JSONArray()
            val folders = List(fArr.length()) { AppFolder.fromJson(fArr.getJSONObject(it)) }
            BackupPayload(appearance, mode, pinned, aliases, hidden, scrim, widgets, aiPreset, folders)
        }
    }
}
