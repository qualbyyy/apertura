package dev.qualbyy.drdlauncher.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

enum class SchedulePreset(
    val label: String,
    val morningStart: Int,
    val focusStart: Int,
    val nightStart: Int
) {
    EARLY("жаворонок (5–11–21)", 5, 11, 21),
    STANDARD("стандарт (6–12–22)", 6, 12, 22),
    OWL("сова (9–14–01)", 9, 14, 1);

    private fun inRange(hour: Int, start: Int, end: Int): Boolean =
        if (start < end) hour in start until end else (hour >= start || hour < end)

    fun resolveMode(hour: Int): ContextMode = when {
        inRange(hour, morningStart, focusStart) -> ContextMode.MORNING
        inRange(hour, focusStart, nightStart) -> ContextMode.FOCUS
        else -> ContextMode.NIGHT
    }
}

enum class ContextMode(val label: String) {
    AUTO("Авто"),
    MORNING("Утро"),
    FOCUS("Фокус"),
    NIGHT("Ночь");

    fun resolved(schedule: SchedulePreset = SchedulePreset.STANDARD): ContextMode {
        if (this != AUTO) return this
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return schedule.resolveMode(hour)
    }

    fun next(): ContextMode = entries[(ordinal + 1) % entries.size]
}

enum class FontProfile(val label: String) {
    UNBOUNDED("Unbounded"),
    EDITORIAL("Editorial"),
    SWISS("Onest"),
    TECHNICAL("Mono"),
    CUSTOM("Свой шрифт")
}

enum class SurfaceStyle(val label: String) {
    BORDERLESS("Чистый"),
    GLASS("Стекло"),
    PAPER("Матовый")
}

enum class ContrastMode(val label: String) {
    AUTO("Авто"),
    DARK("Светлый текст"),
    LIGHT("Тёмный текст")
}

enum class ScrollDirection(val label: String) {
    HORIZONTAL("Горизонтально"),
    VERTICAL("Вертикально")
}

enum class HomeAlignment(val label: String) {
    LEFT("Слева"),
    CENTER("По центру"),
    RIGHT("Справа")
}

enum class AppLanguage(val label: String, val code: String) {
    SYSTEM("Авто", "auto"),
    RU("Русский", "ru"),
    EN("English", "en"),
    ES("Español", "es"),
    DE("Deutsch", "de"),
    FR("Français", "fr"),
    ZH("中文", "zh")
}

enum class AccentPreset(val label: String, val colorInt: Int?) {
    MONO("монохром", null),
    WALLPAPER("из обоев", null),
    COBALT("кобальт", 0xFF1BA1E2.toInt()),
    TEAL("изумруд", 0xFF00ABA9.toInt()),
    OCHRE("охра", 0xFFE59500.toInt()),
    CRIMSON("киноварь", 0xFFD92B2B.toInt()),
    OLIVE("олива", 0xFF6D8764.toInt()),
    STEEL("сталь", 0xFF647687.toInt())
}

enum class AppTextScale(val label: String, val homeSp: Float, val drawerSp: Float) {
    COMPACT("компактно", 18f, 16f),
    NORMAL("стандарт", 21f, 18.5f),
    LARGE("крупно", 25f, 21f)
}

enum class DoubleTapAction(val label: String) {
    AI("AI-экран"),
    SEARCH("поиск приложений"),
    MENU("меню Apertura"),
    NONE("выключено")
}

enum class SwipeDownAction(val label: String) {
    MENU("меню Apertura"),
    NOTIFICATIONS("шторка уведомлений")
}

enum class NotificationBadgeStyle(val label: String) {
    OFF("выкл"),
    DOT("точка"),
    COUNT("число")
}

enum class HapticStrength(val label: String, val amplitude: Int, val tickMs: Long, val confirmMs: Long) {
    OFF("выкл", 0, 0L, 0L),
    LIGHT("слабая", 55, 8L, 14L),
    MEDIUM("средняя", 125, 12L, 22L),
    STRONG("сильная", 220, 18L, 32L)
}

enum class WidgetAlign(val label: String) {
    TOP_LEFT("верх-лево"),
    TOP_RIGHT("верх-право"),
    CENTER_LEFT("центр-лево"),
    CENTER("центр"),
    BOTTOM_LEFT("низ-лево"),
    BOTTOM_RIGHT("низ-право")
}

enum class WidgetSize(val label: String, val scale: Float) {
    SMALL("малый", 0.80f),
    NORMAL("стандарт", 1.0f),
    LARGE("крупный", 1.24f)
}

data class AppearanceConfig(
    val fontProfile: FontProfile = FontProfile.UNBOUNDED,
    val customFontPath: String = "",
    val surfaceStyle: SurfaceStyle = SurfaceStyle.BORDERLESS,
    val contrastMode: ContrastMode = ContrastMode.AUTO,
    val scrollDirection: ScrollDirection = ScrollDirection.HORIZONTAL,
    val homeAlignment: HomeAlignment = HomeAlignment.LEFT,
    val autoOpenKeyboard: Boolean = false,
    val autoLaunchSingle: Boolean = false,
    val accentPreset: AccentPreset = AccentPreset.MONO,
    val appTextScale: AppTextScale = AppTextScale.NORMAL,
    val blurEnabled: Boolean = true,
    val showStatusBar: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
    val searchCalculator: Boolean = true,
    val doubleTapAction: DoubleTapAction = DoubleTapAction.AI,
    val swipeDownAction: SwipeDownAction = SwipeDownAction.MENU,
    val notificationBadgeStyle: NotificationBadgeStyle = NotificationBadgeStyle.OFF,
    val schedulePreset: SchedulePreset = SchedulePreset.STANDARD,
    val miniWidgetLimit: Int = 6,
    val boardColumns: Int = 2,
    val boardCardHeightDp: Int = 124,
    val boardGapDp: Int = 6,
    val showBoardAddButton: Boolean = true,
    val pinnedColumns: Int = 1,
    val language: AppLanguage = AppLanguage.SYSTEM
)

enum class WidgetSpan(val label: String, val colSpan: Int, val rowSpan: Int, val halfSlots: Int) {
    HALF_BY_HALF("0.5×0.5", 1, 1, 1),
    ONE_BY_HALF("1×0.5", 2, 1, 2),
    ONE_BY_ONE("1×1", 2, 2, 2),
    TWO_BY_ONE("2×1", 4, 2, 4),
    ONE_BY_TWO("1×2", 2, 4, 4),
    TWO_BY_TWO("2×2", 4, 4, 8);

    val slotWeight: Int get() = (halfSlots + 1) / 2
}

enum class WidgetPlacement {
    MINI,       // Up to 6 compact cards at top of Home
    BOARD,      // Dedicated scrollable 2-column widget board page
    FULLSCREEN  // Full-bleed carousel page
}

enum class WidgetKind(val label: String) {
    CLOCK("Часы"),
    BATTERY("Батарея"),
    NOTE("Заметка"),
    TIMER("Фокус-таймер"),
    PHOTO("Фото"),
    MEDIA("Сейчас играет"),
    AI_CHAT("AI-экран"),
    HTML_CUSTOM("Код (HTML/CSS/JS)"),
    SYSTEM_WIDGET("Системный виджет"),
    APP_GRID("Приложения")
}

data class AppFolder(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val packages: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("packages", JSONArray(packages))
    }

    companion object {
        fun fromJson(obj: JSONObject): AppFolder {
            val arr = obj.optJSONArray("packages") ?: JSONArray()
            val pkgs = List(arr.length()) { arr.optString(it, "") }.filter { it.isNotBlank() }.distinct()
            return AppFolder(
                id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                name = obj.optString("name", "Папка"),
                packages = pkgs
            )
        }
    }
}

data class WidgetItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val placement: WidgetPlacement,
    val kind: WidgetKind,
    val modes: Set<ContextMode> = setOf(ContextMode.MORNING, ContextMode.FOCUS, ContextMode.NIGHT),
    val subtitle: String = "",
    val body: String = "",
    val accentHex: String = "#F6F6F3",
    val htmlCode: String = "",
    val imagePath: String = "",
    val align: WidgetAlign = WidgetAlign.CENTER_LEFT,
    val size: WidgetSize = WidgetSize.NORMAL,
    val scale: Float = size.scale,
    val showCover: Boolean = true,
    val tapAppPackage: String = "",
    val span: WidgetSpan = WidgetSpan.ONE_BY_ONE,
    val appWidgetId: Int = -1
) {
    fun matches(activeMode: ContextMode, schedule: SchedulePreset = SchedulePreset.STANDARD): Boolean {
        val resolved = activeMode.resolved(schedule)
        return modes.isEmpty() || resolved in modes
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("placement", placement.name)
        put("kind", kind.name)
        put("modes", JSONArray(modes.map { it.name }))
        put("subtitle", subtitle)
        put("body", body)
        put("accentHex", accentHex)
        put("htmlCode", htmlCode)
        put("imagePath", imagePath)
        put("align", align.name)
        put("size", size.name)
        put("scale", scale.coerceIn(0.50f, 2.20f).toDouble())
        put("showCover", showCover)
        put("tapAppPackage", tapAppPackage)
        put("span", span.name)
        put("appWidgetId", appWidgetId)
    }

    companion object {
        fun fromJson(obj: JSONObject): WidgetItem {
            val modeArr = obj.optJSONArray("modes")
            val parsedModes = buildSet {
                if (modeArr != null) {
                    for (i in 0 until modeArr.length()) {
                        runCatching { ContextMode.valueOf(modeArr.getString(i)) }
                            .getOrNull()
                            ?.takeIf { it != ContextMode.AUTO }
                            ?.let(::add)
                    }
                }
            }
            val parsedSize = runCatching { WidgetSize.valueOf(obj.optString("size")) }
                .getOrDefault(WidgetSize.NORMAL)
            val parsedScale = if (obj.has("scale")) {
                obj.optDouble("scale", parsedSize.scale.toDouble()).toFloat().coerceIn(0.50f, 2.20f)
            } else {
                parsedSize.scale
            }
            return WidgetItem(
                id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                title = obj.optString("title", "Виджет"),
                placement = runCatching { WidgetPlacement.valueOf(obj.optString("placement")) }
                    .getOrDefault(WidgetPlacement.FULLSCREEN),
                kind = runCatching { WidgetKind.valueOf(obj.optString("kind")) }
                    .getOrDefault(WidgetKind.NOTE),
                modes = parsedModes.ifEmpty { setOf(ContextMode.MORNING, ContextMode.FOCUS, ContextMode.NIGHT) },
                subtitle = obj.optString("subtitle", ""),
                body = obj.optString("body", ""),
                accentHex = obj.optString("accentHex", "#F6F6F3"),
                htmlCode = obj.optString("htmlCode", ""),
                imagePath = obj.optString("imagePath", ""),
                align = runCatching { WidgetAlign.valueOf(obj.optString("align")) }
                    .getOrDefault(WidgetAlign.CENTER_LEFT),
                size = parsedSize,
                scale = parsedScale,
                showCover = obj.optBoolean("showCover", true),
                tapAppPackage = obj.optString("tapAppPackage", ""),
                span = runCatching { WidgetSpan.valueOf(obj.optString("span")) }
                    .getOrDefault(WidgetSpan.ONE_BY_ONE),
                appWidgetId = obj.optInt("appWidgetId", -1)
            )
        }
    }
}

data class WallpaperConfig(
    val customImagePath: String = "",
    val scrimAlpha: Float = 0.28f
)

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val userSerial: Long = 0L,
    val isWorkProfile: Boolean = false
)

data class ChatMessage(
    val role: String,
    val content: String
)

data class TimerState(
    val endTimeMs: Long = 0L,
    val pausedRemainingMs: Long = 0L,
    val isRunning: Boolean = false
)

data class MediaState(
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val packageName: String = "",
    val hasSession: Boolean = false,
    val albumArt: android.graphics.Bitmap? = null
)

enum class AiIconPreset(val label: String) {
    AUTO("авто"),
    APERTURA("Apertura"),
    OPENAI("OpenAI"),
    GEMINI("Gemini"),
    CLAUDE("Claude"),
    OPENROUTER("OpenRouter"),
    OLLAMA("Ollama"),
    CUSTOM("своя")
}

data class AiConfig(
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val apiKey: String = "",
    val model: String = "openai/gpt-4o-mini",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val iconPreset: AiIconPreset = AiIconPreset.AUTO,
    val customIconPath: String = ""
) {
    fun resolvedIconPreset(): AiIconPreset {
        if (iconPreset != AiIconPreset.AUTO) return iconPreset
        val url = baseUrl.lowercase()
        val m = model.lowercase()
        return when {
            "openrouter.ai" in url -> AiIconPreset.OPENROUTER
            "api.openai.com" in url -> AiIconPreset.OPENAI
            "generativelanguage.googleapis.com" in url -> AiIconPreset.GEMINI
            "anthropic.com" in url -> AiIconPreset.CLAUDE
            "11434" in url || "ollama" in url -> AiIconPreset.OLLAMA
            "claude" in m -> AiIconPreset.CLAUDE
            "gemini" in m -> AiIconPreset.GEMINI
            "gpt" in m || m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4") -> AiIconPreset.OPENAI
            "llama" in m || "qwen" in m || "mistral" in m -> AiIconPreset.OLLAMA
            else -> AiIconPreset.APERTURA
        }
    }

    companion object {
        const val LEGACY_SYSTEM_PROMPT =
            "Ты лаконичный ассистент внутри минималистичного Android-лаунчера. Отвечай коротко и по делу."
        const val DEFAULT_SYSTEM_PROMPT =
            "Ты встроенный ассистент в минималистичном Android-лаунчере Apertura. " +
            "Отвечай на языке пользователя естественно, чётко и сразу по сути — без вступлений вроде «Конечно!», воды и канцелярита. " +
            "Пиши обычным чистым текстом без Markdown-разметки (без **, ###, списков с дефисами на пол-экрана), " +
            "короткими абзацами, удобными для чтения с экрана телефона. " +
            "Если вопрос простой — уложись в 1–3 предложения; если нужен разбор — структурируй коротко по пунктам."
    }
}
