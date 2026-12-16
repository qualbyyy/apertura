package dev.qualbyy.drdlauncher.widget

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import dev.qualbyy.drdlauncher.data.AiClient
import dev.qualbyy.drdlauncher.data.AperturaNotificationService
import dev.qualbyy.drdlauncher.data.AppRepository
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.SmartSearch
import dev.qualbyy.drdlauncher.ui.Ds.toCssHex
import dev.qualbyy.drdlauncher.ui.Ds.toCssRgba
import dev.qualbyy.drdlauncher.ui.Haptics
import dev.qualbyy.drdlauncher.ui.WallpaperThemeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sandboxed JS bridge exposed as `window.DRD` inside custom HTML/CSS/JS widgets.
 * Raw API keys are never exposed to JS; AI calls execute natively via Kotlin.
 */
class DrdJsBridge(
    private val context: Context,
    private val widgetId: String,
    private val store: LauncherStore,
    private val appRepo: AppRepository,
    private val aiClient: AiClient,
    private val scope: CoroutineScope,
    private val webViewProvider: () -> WebView?
) {
    private val validCallback = Regex("^[A-Za-z_][A-Za-z0-9_]*$")

    @JavascriptInterface
    fun getBattery(): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return JSONObject().put("level", pct).put("charging", charging).toString()
    }

    @JavascriptInterface
    fun getMode(): String =
        store.getContextMode().resolved(store.getAppearance().schedulePreset).name

    @JavascriptInterface
    fun getTheme(): String {
        val appearance = store.getAppearance()
        val palette = WallpaperThemeEngine.resolvePalette(context, store.getWallpaperConfig(), appearance)
        return JSONObject()
            .put("isLight", palette.isLightBackdrop)
            .put("ink", palette.inkPrimary.toCssRgba())
            .put("inkSecondary", palette.inkSecondary.toCssRgba())
            .put("accent", palette.accent.toCssHex())
            .put("fontProfile", appearance.fontProfile.name)
            .put("surfaceStyle", appearance.surfaceStyle.name)
            .toString()
    }

    @JavascriptInterface
    fun getApps(): String {
        val aliases = store.getAppAliases()
        val hidden = store.getHiddenPackages()
        val arr = JSONArray()
        appRepo.loadApps()
            .filterNot { it.key in hidden || it.packageName in hidden }
            .forEach { app ->
                val label = aliases[app.key] ?: aliases[app.packageName] ?: app.label
                arr.put(JSONObject().put("label", label).put("packageName", app.packageName).put("key", app.key))
            }
        return arr.toString()
    }

    @JavascriptInterface
    fun launchApp(packageName: String): Boolean = appRepo.launch(packageName)

    @JavascriptInterface
    fun openUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme !in setOf("http", "https", "mailto", "tel")) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    @JavascriptInterface
    fun findApp(query: String): String {
        val q = query.trim()
        if (q.isEmpty()) return "{}"
        val aliases = store.getAppAliases()
        val hidden = store.getHiddenPackages()
        val match = appRepo.loadApps()
            .filterNot { it.key in hidden || it.packageName in hidden }
            .firstOrNull { app ->
                val label = aliases[app.key] ?: aliases[app.packageName] ?: app.label
                SmartSearch.matchesApp(label, q) || app.packageName.lowercase().contains(q.lowercase())
            } ?: return "{}"
        val label = aliases[match.key] ?: aliases[match.packageName] ?: match.label
        return JSONObject()
            .put("label", label)
            .put("packageName", match.packageName)
            .toString()
    }

    @JavascriptInterface
    fun launchAppByName(query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        val aliases = store.getAppAliases()
        val hidden = store.getHiddenPackages()
        val match = appRepo.loadApps()
            .filterNot { it.key in hidden || it.packageName in hidden }
            .firstOrNull { app ->
                val label = aliases[app.key] ?: aliases[app.packageName] ?: app.label
                SmartSearch.matchesApp(label, q) || app.packageName.lowercase().contains(q.lowercase())
            } ?: return false
        return appRepo.launch(match.packageName, match.activityName, match.userSerial)
    }

    @JavascriptInterface
    fun getStorage(key: String): String = store.getWidgetKv(widgetId, key)

    @JavascriptInterface
    fun setStorage(key: String, value: String) {
        store.setWidgetKv(widgetId, key, value)
    }

    @JavascriptInterface
    fun getNextAlarm(): String {
        val am = context.getSystemService(AlarmManager::class.java)
        val info = runCatching { am?.nextAlarmClock }.getOrNull() ?: return "{}"
        val ts = info.triggerTime
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return JSONObject()
            .put("time", fmt.format(Date(ts)))
            .put("timestamp", ts)
            .toString()
    }

    @JavascriptInterface
    fun getMedia(): String {
        val m = AperturaNotificationService.mediaState
        return JSONObject()
            .put("title", m.title)
            .put("artist", m.artist)
            .put("isPlaying", m.isPlaying)
            .put("hasSession", m.hasSession)
            .toString()
    }

    @JavascriptInterface
    fun haptic() {
        scope.launch(Dispatchers.Main) {
            val wv = webViewProvider() ?: return@launch
            if (wv.isAttachedToWindow) {
                runCatching { Haptics.tick(wv) }
            }
        }
    }

    @JavascriptInterface
    fun askAI(prompt: String, callbackName: String) {
        if (!validCallback.matches(callbackName)) return
        scope.launch(Dispatchers.Main) {
            val cfg = withContext(Dispatchers.IO) { store.getAiConfig() }
            val result = aiClient.chat(cfg, prompt)
            val textArg = JSONObject.quote(result.getOrNull() ?: "")
            val errArg = JSONObject.quote(result.exceptionOrNull()?.message ?: "")
            val wv = webViewProvider() ?: return@launch
            if (wv.isAttachedToWindow) {
                runCatching {
                    wv.evaluateJavascript(
                        "window['$callbackName'] && window['$callbackName']($textArg, $errArg);",
                        null
                    )
                }
            }
        }
    }
}
