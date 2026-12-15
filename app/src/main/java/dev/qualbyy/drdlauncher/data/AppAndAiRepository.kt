package dev.qualbyy.drdlauncher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppShortcutItem(
    val id: String,
    val label: String,
    val info: ShortcutInfo
)

class AppRepository(private val context: Context) {
    private val launcherApps: LauncherApps? = context.getSystemService(LauncherApps::class.java)
    private val userManager: UserManager? = context.getSystemService(UserManager::class.java)

    fun loadApps(): List<AppEntry> {
        val selfPkg = context.packageName
        val la = launcherApps
        val um = userManager
        if (la != null && um != null) {
            val result = mutableListOf<AppEntry>()
            val primaryProfile = Process.myUserHandle()
            val profiles = runCatching { um.userProfiles }.getOrDefault(listOf(primaryProfile))
            for (profile in profiles) {
                val serial = um.getSerialNumberForUser(profile)
                val isWork = profile != primaryProfile
                val activities = runCatching { la.getActivityList(null, profile) }.getOrDefault(emptyList())
                for (info in activities) {
                    val pkg = info.applicationInfo.packageName
                    if (pkg == selfPkg) continue
                    result.add(
                        AppEntry(
                            label = info.label?.toString() ?: pkg,
                            packageName = pkg,
                            activityName = info.componentName.className,
                            userSerial = serial,
                            isWorkProfile = isWork
                        )
                    )
                }
            }
            if (result.isNotEmpty()) {
                return result
                    .distinctBy { "${it.packageName}:${it.userSerial}" }
                    .sortedBy { it.label.lowercase() }
            }
        }

        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .asSequence()
            .filter { it.activityInfo.packageName != selfPkg }
            .map { info ->
                AppEntry(
                    label = info.loadLabel(pm).toString(),
                    packageName = info.activityInfo.packageName,
                    activityName = info.activityInfo.name
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    private fun resolveUser(userSerial: Long): UserHandle {
        if (userSerial == 0L) return Process.myUserHandle()
        return userManager?.getUserForSerialNumber(userSerial) ?: Process.myUserHandle()
    }

    fun launch(packageName: String, activityName: String = "", userSerial: Long = 0L): Boolean {
        val la = launcherApps
        if (la != null && activityName.isNotBlank()) {
            val started = runCatching {
                la.startMainActivity(
                    ComponentName(packageName, activityName),
                    resolveUser(userSerial),
                    null,
                    null
                )
                true
            }.getOrDefault(false)
            if (started) return true
        }
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    fun getShortcuts(packageName: String, userSerial: Long = 0L, maxCount: Int = 4): List<AppShortcutItem> {
        val la = launcherApps ?: return emptyList()
        if (!runCatching { la.hasShortcutHostPermission() }.getOrDefault(false)) return emptyList()
        return runCatching {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            }
            la.getShortcuts(query, resolveUser(userSerial))
                .orEmpty()
                .filter { it.isEnabled }
                .sortedBy { it.rank }
                .take(maxCount)
                .map { s ->
                    AppShortcutItem(
                        id = s.id,
                        label = (s.shortLabel ?: s.longLabel ?: s.id).toString(),
                        info = s
                    )
                }
        }.getOrDefault(emptyList())
    }

    fun launchShortcut(shortcut: AppShortcutItem): Boolean {
        val la = launcherApps ?: return false
        return runCatching {
            la.startShortcut(shortcut.info, null, null)
            true
        }.getOrDefault(false)
    }
}

/** Zero-dependency OpenAI-compatible chat client (OpenRouter, OpenAI, Gemini compat, Ollama). */
class AiClient {

    suspend fun chat(
        config: AiConfig,
        userPrompt: String,
        systemOverride: String? = null
    ): Result<String> = chat(
        config = config,
        history = listOf(ChatMessage("user", userPrompt)),
        systemOverride = systemOverride
    )

    suspend fun chat(
        config: AiConfig,
        history: List<ChatMessage>,
        systemOverride: String? = null,
        maxTokens: Int? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = config.baseUrl.trim().trimEnd('/')
            require(base.isNotEmpty()) { "Не указан Base URL API" }
            val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (config.apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${config.apiKey}")
                }
            }

            try {
                val messages = JSONArray().apply {
                    val sys = systemOverride ?: config.systemPrompt
                    if (sys.isNotBlank()) {
                        put(JSONObject().put("role", "system").put("content", sys))
                    }
                    history.forEach { msg ->
                        put(JSONObject().put("role", msg.role).put("content", msg.content))
                    }
                }

                val payload = JSONObject().apply {
                    put("model", config.model.ifBlank { "openai/gpt-4o-mini" })
                    put("messages", messages)
                    put("temperature", 0.7)
                    if (maxTokens != null) put("max_tokens", maxTokens)
                }

                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: ""

                if (code !in 200..299) {
                    error("API $code: ${body.take(240)}")
                }

                val json = JSONObject(body)
                val content = json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                content.trim()
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun testConnection(config: AiConfig): Result<Long> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        chat(
            config = config,
            history = listOf(ChatMessage("user", "Reply with one word: ok")),
            systemOverride = "Reply with 'ok' only.",
            maxTokens = 8
        ).map { System.currentTimeMillis() - start }
    }

    /** Fetches available model IDs from an OpenAI-compatible GET /models endpoint (with Ollama /api/tags fallback). */
    suspend fun fetchModels(config: AiConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = config.baseUrl.trim().trimEnd('/').removeSuffix("/chat/completions")
            require(base.isNotEmpty()) { "Не указан Base URL API" }
            val endpoint = if (base.endsWith("/models")) base else "$base/models"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 20_000
                if (config.apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${config.apiKey}")
                }
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    error("API $code: ${body.take(200)}")
                }
                parseModelIdsFromJson(body)
            } finally {
                conn.disconnect()
            }
        }
    }

    companion object {
        fun parseModelIdsFromJson(rawJson: String): List<String> {
            val root = JSONObject(rawJson)
            val ids = mutableListOf<String>()
            val dataArr = root.optJSONArray("data")
            if (dataArr != null) {
                for (i in 0 until dataArr.length()) {
                    val id = dataArr.optJSONObject(i)?.optString("id", "")?.trim().orEmpty()
                    if (id.isNotEmpty()) ids.add(id.removePrefix("models/"))
                }
            }
            val modelsArr = root.optJSONArray("models")
            if (modelsArr != null) {
                for (i in 0 until modelsArr.length()) {
                    val obj = modelsArr.optJSONObject(i)
                    val id = (obj?.optString("id", "")?.ifBlank { obj.optString("name", "") } ?: "").trim()
                    if (id.isNotEmpty()) ids.add(id.removePrefix("models/"))
                }
            }
            return ids.distinct().sortedBy { it.lowercase() }
        }
    }

    private fun buildDesignContract(placement: WidgetPlacement, appearance: AppearanceConfig): String {
        val layoutSpec = if (placement == WidgetPlacement.MINI || placement == WidgetPlacement.BOARD) {
            """
            TARGET: Compact mini widget (~165x136dp) inside a 2-column launcher grid.
            - Keep at most 2 typographic levels (1 metric/title + 1 micro caption).
            - Padding 12px 14px, 100vw x 100vh, overflow: hidden, zero scrollbars.
            """.trimIndent()
        } else {
            """
            TARGET: Fullscreen 100vw x 100vh widget page in an editorial minimalist launcher.
            - Use padding: calc(var(--drd-safe-top, 44px) + 18px) 28px calc(var(--drd-safe-bottom, 24px) + 28px);
            - Overflow: hidden, generous whitespace, calm Swiss/editorial hierarchy.
            """.trimIndent()
        }

        return """
            You are a senior Swiss/editorial UI designer building a widget for `Apertura`.
            $layoutSpec

            DESIGN CONTRACT (STRICTLY ENFORCED — tokens are pre-injected as <style id="drd-tokens">):
            1. ABSOLUTE ZERO UNREQUESTED TEXT OR TITLES (HIGHEST PRIORITY):
               - NEVER add widget titles, headers, kickers, brand names ("APERTURA", "APERTURA WIDGET"), subtitles, status tags, or hints ("TAP TO LAUNCH", "CLICK TO OPEN", "НАЖМИ ЧТОБЫ ОТКРЫТЬ") unless the user EXPLICITLY asked for that exact text.
               - Render ONLY the exact visual element(s) requested. If the user asks for "only a button" ("только кнопку") or a clock/counter, render ONLY that single element centered on a transparent background with ZERO extra labels above or below.
            2. ALWAYS use the injected CSS variables instead of hardcoded colors or fonts:
               - Typography: var(--drd-font-display) for hero numbers/titles, var(--drd-font-ui) for labels, var(--drd-font-mono) for metadata.
               - Colors: var(--drd-ink) primary text, var(--drd-ink-2) secondary, var(--drd-ink-3) muted, var(--drd-surface) subtle card tint, var(--drd-border) 1px hairline, var(--drd-accent) muted wallpaper accent.
               - Active profile: ${appearance.fontProfile.name}, surface: ${appearance.surfaceStyle.name}.
            3. NEVER hardcode dark backgrounds (#000, #111, #08080A) on body — keep background transparent so the user's wallpaper shows through!
            4. FORBIDDEN AI SLOP: NO neon cyan/purple/blue gradients, NO glowing box-shadows, NO emojis as icons (use crisp inline SVG with stroke="currentColor" stroke-width="1.5" fill="none"), NO nested cards inside cards, NO external CDNs/fonts, NO footer watermarks/credits, NO fake sci-fi filler text ("ONLINE", "SECURE PROTOCOL", "pulse sync", fake counters/clickers when an app was requested), and NEVER call window.alert(), window.confirm(), or window.prompt() (edit inline with contenteditable or custom UI).
            5. REAL APP LAUNCHING: If the user asks for a widget for an app (e.g. "виджет для Exteraless", "кнопка Telegram"), the widget MUST actually launch that app on tap using `DRD.launchApp('exact.package.name')` (if provided in MATCHED INSTALLED APPS below) or `DRD.launchAppByName('AppName')`. Play any visual tap effect + `DRD.haptic()` first, then launch after ~180–260ms via `setTimeout`. NEVER make a fake clicker or random quote generator instead of launching the app!
            6. Use font-variant-numeric: tabular-nums on clocks/counters. Keep sharp 0px geometry (`border-radius: 0`) unless user explicitly asks for rounded corners. Handle missing window.DRD gracefully.
            7. Native JS bridge `window.DRD`:
               - DRD.getBattery() -> '{"level":85,"charging":false}'
               - DRD.getMode() -> "MORNING" | "FOCUS" | "NIGHT"
               - DRD.getTheme() -> '{"isLight":false,"ink":"...","accent":"..."}'
               - DRD.getApps() -> JSON array of {label, packageName}
               - DRD.findApp(query) -> JSON {label, packageName} or '{}'
               - DRD.launchApp(pkg) -> boolean
               - DRD.launchAppByName(query) -> boolean (smart fuzzy/translit launch)
               - DRD.getStorage(k) / DRD.setStorage(k, v)
               - DRD.getNextAlarm() -> '{"time":"07:30","timestamp":...}' or '{}'
               - DRD.getMedia() -> '{"title":"...","artist":"...","isPlaying":true,"hasSession":true}'
               - DRD.haptic() -> triggers subtle tactile tick
               - DRD.askAI(prompt, cbName)
            8. Return ONLY raw valid HTML starting with <!DOCTYPE html> and ending with </html>. No markdown fences or prose.

            GOLD-STANDARD STYLE REFERENCE (notice: NO extra title/kicker/hint text!):
            <!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no"><style>body{height:100vh;width:100vw;display:flex;flex-direction:column;justify-content:center;align-items:center;background:transparent;}.hero{font-family:var(--drd-font-display);font-size:48px;font-weight:300;letter-spacing:-.04em;font-variant-numeric:tabular-nums;color:var(--drd-ink)}</style></head><body><div class="hero">24:00</div></body></html>
        """.trimIndent()
    }

    private fun buildAppContextHint(prompt: String, installedApps: List<AppEntry>): String {
        if (installedApps.isEmpty()) return ""
        val tokens = prompt.split(Regex("[\\s,.;:!?()\"'«»]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
        val matched = installedApps.filter { app ->
            tokens.any { tok ->
                SmartSearch.matchesApp(app.label, tok) ||
                    app.packageName.lowercase().contains(tok.lowercase())
            }
        }.take(6)
        if (matched.isEmpty()) return ""
        val lines = matched.joinToString("\n") { "- ${it.label} -> packageName: ${it.packageName}" }
        return "\n\nMATCHED INSTALLED APPS ON USER'S DEVICE (use exact packageName with DRD.launchApp):\n$lines"
    }

    suspend fun generateWidgetHtml(
        config: AiConfig,
        description: String,
        placement: WidgetPlacement,
        appearance: AppearanceConfig = AppearanceConfig(),
        installedApps: List<AppEntry> = emptyList()
    ): Result<String> {
        val sys = buildDesignContract(placement, appearance) + buildAppContextHint(description, installedApps)
        return chat(config, description, systemOverride = sys).map(::extractHtml)
    }

    suspend fun refineWidgetHtml(
        config: AiConfig,
        currentHtml: String,
        tweakPrompt: String,
        placement: WidgetPlacement,
        appearance: AppearanceConfig = AppearanceConfig(),
        installedApps: List<AppEntry> = emptyList()
    ): Result<String> {
        val sys = buildDesignContract(placement, appearance) + buildAppContextHint(tweakPrompt, installedApps)
        val user = """
            Modify this existing widget HTML strictly according to the user's request.
            PRESERVE the existing structure/layout and ONLY apply the requested change — do NOT rebuild from scratch and do NOT add any unrequested titles, headers, or hints.
            User request: $tweakPrompt

            Current HTML:
            $currentHtml
        """.trimIndent()
        return chat(config, user, systemOverride = sys).map(::extractHtml)
    }

    private fun extractHtml(raw: String): String {
        val fence = Regex("```(?:html)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        return fence.find(raw)?.groupValues?.get(1)?.trim() ?: raw.trim()
    }
}
