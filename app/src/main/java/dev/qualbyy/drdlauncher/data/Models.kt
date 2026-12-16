package dev.qualbyy.drdlauncher.data

import dev.qualbyy.drdlauncher.ui.L10n
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

enum class SchedulePreset(
    val morningStart: Int,
    val focusStart: Int,
    val nightStart: Int
) {
    EARLY(5, 11, 21),
    STANDARD(6, 12, 22),
    OWL(9, 14, 1);

    val label: String
        get() = when (this) {
            EARLY -> L10n.t("жаворонок (5–11–21)", "early bird (5–11–21)", "madrugador (5–11–21)", "frühaufsteher (5–11–21)", "lève-tôt (5–11–21)", "早起 (5–11–21)")
            STANDARD -> L10n.t("стандарт (6–12–22)", "standard (6–12–22)", "estándar (6–12–22)", "standard (6–12–22)", "standard (6–12–22)", "标准 (6–12–22)")
            OWL -> L10n.t("сова (9–14–01)", "night owl (9–14–01)", "noctámbulo (9–14–01)", "nachteule (9–14–01)", "couche-tard (9–14–01)", "夜猫子 (9–14–01)")
        }

    private fun inRange(hour: Int, start: Int, end: Int): Boolean =
        if (start < end) hour in start until end else (hour >= start || hour < end)

    fun resolveMode(hour: Int): ContextMode = when {
        inRange(hour, morningStart, focusStart) -> ContextMode.MORNING
        inRange(hour, focusStart, nightStart) -> ContextMode.FOCUS
        else -> ContextMode.NIGHT
    }
}

enum class ContextMode {
    AUTO,
    MORNING,
    FOCUS,
    NIGHT;

    val label: String
        get() = when (this) {
            AUTO -> L10n.t("Авто", "Auto", "Auto", "Auto", "Auto", "自动")
            MORNING -> L10n.t("Утро", "Morning", "Mañana", "Morgen", "Matin", "早晨")
            FOCUS -> L10n.t("Фокус", "Focus", "Enfoque", "Fokus", "Focus", "专注")
            NIGHT -> L10n.t("Ночь", "Night", "Noche", "Nacht", "Nuit", "夜间")
        }

    fun resolved(schedule: SchedulePreset = SchedulePreset.STANDARD): ContextMode {
        if (this != AUTO) return this
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return schedule.resolveMode(hour)
    }

    fun next(): ContextMode = entries[(ordinal + 1) % entries.size]
}

enum class FontProfile {
    UNBOUNDED,
    EDITORIAL,
    SWISS,
    TECHNICAL,
    CUSTOM;

    val label: String
        get() = when (this) {
            UNBOUNDED -> "Unbounded"
            EDITORIAL -> "Editorial"
            SWISS -> "Onest"
            TECHNICAL -> "Mono"
            CUSTOM -> L10n.t("Свой шрифт", "Custom font", "Fuente propia", "Eigene Schrift", "Police perso", "自定义字体")
        }
}

enum class SurfaceStyle {
    BORDERLESS,
    GLASS,
    PAPER;

    val label: String
        get() = when (this) {
            BORDERLESS -> L10n.t("Чистый", "Borderless", "Sin bordes", "Rahmenlos", "Sans bord", "无边框")
            GLASS -> L10n.t("Стекло", "Glass", "Cristal", "Glas", "Verre", "玻璃")
            PAPER -> L10n.t("Матовый", "Matte", "Mate", "Matt", "Mat", "磨砂")
        }
}

enum class ContrastMode {
    AUTO,
    DARK,
    LIGHT;

    val label: String
        get() = when (this) {
            AUTO -> L10n.t("Авто", "Auto", "Auto", "Auto", "Auto", "自动")
            DARK -> L10n.t("Светлый текст", "Light text", "Texto claro", "Heller Text", "Texte clair", "浅色文字")
            LIGHT -> L10n.t("Тёмный текст", "Dark text", "Texto oscuro", "Dunkler Text", "Texte sombre", "深色文字")
        }
}

enum class ScrollDirection {
    HORIZONTAL,
    VERTICAL;

    val label: String
        get() = when (this) {
            HORIZONTAL -> L10n.t("Горизонтально", "Horizontal", "Horizontal", "Horizontal", "Horizontal", "横向")
            VERTICAL -> L10n.t("Вертикально", "Vertical", "Vertical", "Vertikal", "Vertical", "纵向")
        }
}

enum class HomeAlignment {
    LEFT,
    CENTER,
    RIGHT;

    val label: String
        get() = when (this) {
            LEFT -> L10n.t("Слева", "Left", "Izquierda", "Links", "Gauche", "左对齐")
            CENTER -> L10n.t("По центру", "Center", "Centro", "Mitte", "Centre", "居中")
            RIGHT -> L10n.t("Справа", "Right", "Derecha", "Rechts", "Droite", "右对齐")
        }
}

enum class AppLanguage(val code: String) {
    SYSTEM("auto"),
    RU("ru"),
    EN("en"),
    ES("es"),
    DE("de"),
    FR("fr"),
    ZH("zh");

    val label: String
        get() = when (this) {
            SYSTEM -> L10n.t("Авто", "Auto", "Auto", "Auto", "Auto", "自动")
            RU -> "Русский"
            EN -> "English"
            ES -> "Español"
            DE -> "Deutsch"
            FR -> "Français"
            ZH -> "中文"
        }
}

enum class AccentPreset(val colorInt: Int?) {
    MONO(null),
    WALLPAPER(null),
    COBALT(0xFF1BA1E2.toInt()),
    TEAL(0xFF00ABA9.toInt()),
    OCHRE(0xFFE59500.toInt()),
    CRIMSON(0xFFD92B2B.toInt()),
    OLIVE(0xFF6D8764.toInt()),
    STEEL(0xFF647687.toInt());

    val label: String
        get() = when (this) {
            MONO -> L10n.t("монохром", "mono", "mono", "mono", "mono", "单色")
            WALLPAPER -> L10n.t("из обоев", "wallpaper", "fondo", "hintergrund", "fond", "取自壁纸")
            COBALT -> L10n.t("кобальт", "cobalt", "cobalto", "kobalt", "cobalt", "钴蓝")
            TEAL -> L10n.t("изумруд", "teal", "turquesa", "türkis", "sarcelle", "青绿")
            OCHRE -> L10n.t("охра", "ochre", "ocre", "ocker", "ocre", "赭黄")
            CRIMSON -> L10n.t("киноварь", "crimson", "carmesí", "karmin", "carmin", "绯红")
            OLIVE -> L10n.t("олива", "olive", "oliva", "olive", "olive", "橄榄")
            STEEL -> L10n.t("сталь", "steel", "acero", "stahl", "acier", "钢灰")
        }
}

enum class AppTextScale(val homeSp: Float, val drawerSp: Float) {
    COMPACT(18f, 16f),
    NORMAL(21f, 18.5f),
    LARGE(25f, 21f);

    val label: String
        get() = when (this) {
            COMPACT -> L10n.t("компактно", "compact", "compacto", "kompakt", "compact", "紧凑")
            NORMAL -> L10n.t("стандарт", "normal", "normal", "standard", "normal", "标准")
            LARGE -> L10n.t("крупно", "large", "grande", "groß", "grand", "大号")
        }
}

enum class DoubleTapAction {
    AI,
    SEARCH,
    MENU,
    NONE;

    val label: String
        get() = when (this) {
            AI -> L10n.t("AI-экран", "AI screen", "pantalla IA", "KI-Bildschirm", "écran IA", "AI 屏幕")
            SEARCH -> L10n.t("поиск приложений", "app search", "buscar apps", "App-Suche", "recherche d'apps", "搜索应用")
            MENU -> L10n.t("меню Apertura", "Apertura menu", "menú Apertura", "Apertura-Menü", "menu Apertura", "Apertura 菜单")
            NONE -> L10n.t("выключено", "off", "desactivado", "aus", "désactivé", "关闭")
        }
}

enum class SwipeDownAction {
    MENU,
    NOTIFICATIONS;

    val label: String
        get() = when (this) {
            MENU -> L10n.t("меню Apertura", "Apertura menu", "menú Apertura", "Apertura-Menü", "menu Apertura", "Apertura 菜单")
            NOTIFICATIONS -> L10n.t("шторка уведомлений", "notification shade", "panel de notificaciones", "Benachrichtigungen", "volet de notifications", "通知栏")
        }
}

enum class NotificationBadgeStyle {
    OFF,
    DOT,
    COUNT;

    val label: String
        get() = when (this) {
            OFF -> L10n.off
            DOT -> L10n.t("точка", "dot", "punto", "punkt", "point", "圆点")
            COUNT -> L10n.t("число", "count", "número", "anzahl", "nombre", "数字")
        }
}

enum class HapticStrength(val amplitude: Int, val tickMs: Long, val confirmMs: Long) {
    OFF(0, 0L, 0L),
    LIGHT(55, 8L, 14L),
    MEDIUM(125, 12L, 22L),
    STRONG(220, 18L, 32L);

    val label: String
        get() = when (this) {
            OFF -> L10n.off
            LIGHT -> L10n.t("слабая", "light", "suave", "leicht", "faible", "轻")
            MEDIUM -> L10n.t("средняя", "medium", "media", "mittel", "moyenne", "中")
            STRONG -> L10n.t("сильная", "strong", "fuerte", "stark", "forte", "强")
        }
}

enum class WidgetAlign {
    TOP_LEFT,
    TOP_RIGHT,
    CENTER_LEFT,
    CENTER,
    BOTTOM_LEFT,
    BOTTOM_RIGHT;

    val label: String
        get() = when (this) {
            TOP_LEFT -> L10n.t("верх-лево", "top-left", "arr-izq", "oben-links", "haut-gauche", "左上")
            TOP_RIGHT -> L10n.t("верх-право", "top-right", "arr-der", "oben-rechts", "haut-droite", "右上")
            CENTER_LEFT -> L10n.t("центр-лево", "center-left", "cen-izq", "mitte-links", "centre-gauche", "左中")
            CENTER -> L10n.t("центр", "center", "centro", "mitte", "centre", "居中")
            BOTTOM_LEFT -> L10n.t("низ-лево", "bottom-left", "abj-izq", "unten-links", "bas-gauche", "左下")
            BOTTOM_RIGHT -> L10n.t("низ-право", "bottom-right", "abj-der", "unten-rechts", "bas-droite", "右下")
        }
}

enum class WidgetSize(val scale: Float) {
    SMALL(0.80f),
    NORMAL(1.0f),
    LARGE(1.24f);

    val label: String
        get() = when (this) {
            SMALL -> L10n.t("малый", "small", "pequeño", "klein", "petit", "小")
            NORMAL -> L10n.t("стандарт", "normal", "normal", "standard", "normal", "中")
            LARGE -> L10n.t("крупный", "large", "grande", "groß", "grand", "大")
        }
}

enum class BatteryFillSide {
    LEFT,
    RIGHT,
    TOP,
    BOTTOM;

    val label: String
        get() = when (this) {
            LEFT -> L10n.t("слева", "left", "izquierda", "links", "gauche", "左")
            RIGHT -> L10n.t("справа", "right", "derecha", "rechts", "droite", "右")
            TOP -> L10n.t("сверху", "top", "arriba", "oben", "haut", "上")
            BOTTOM -> L10n.t("снизу", "bottom", "abajo", "unten", "bas", "下")
        }
}

enum class FolderPreviewMode {
    COMPACT_HEADER,
    PREVIEW_LIST;

    val label: String
        get() = when (this) {
            COMPACT_HEADER -> L10n.t("только заголовок", "header only", "solo título", "nur titel", "titre seul", "仅标题")
            PREVIEW_LIST -> L10n.t("превью списка", "app preview", "vista previa", "listen-vorschau", "aperçu liste", "列表预览")
        }
}

enum class AppIconPosition {
    OFF,
    LEFT,
    RIGHT;

    val label: String
        get() = when (this) {
            OFF -> L10n.off
            LEFT -> L10n.t("слева", "left", "izquierda", "links", "gauche", "左侧")
            RIGHT -> L10n.t("справа", "right", "derecha", "rechts", "droite", "右侧")
        }
}

enum class AppIconMode {
    ORIGINAL,
    MONOCHROME,
    ONLINE_PACK;

    val label: String
        get() = when (this) {
            ORIGINAL -> L10n.t("обычные", "original", "originales", "original", "originales", "原始")
            MONOCHROME -> L10n.t("монохром", "monochrome", "monocromo", "monochrom", "monochrome", "单色")
            ONLINE_PACK -> L10n.t("онлайн-пак", "online pack", "pack online", "online-paket", "pack en ligne", "在线图标包")
        }

    companion object {
        fun parseLegacy(raw: String?): AppIconMode = when (raw) {
            "MONOCHROME", "MONOCHROME_NATIVE", "MONOCHROME_FORCED" -> MONOCHROME
            "ONLINE_PACK" -> ONLINE_PACK
            else -> ORIGINAL
        }
    }
}

enum class OnlineIconPack(val label: String) {
    LAWNICONS("Lawnicons"),
    ARCTICONS("Arcticons")
}

enum class AppIconOverrideMode {
    INHERIT,
    ORIGINAL,
    MONOCHROME,
    MONOCHROME_FORCED,
    ONLINE_PACK,
    CUSTOM;

    val label: String
        get() = when (this) {
            INHERIT -> L10n.t("как глобально", "follow global", "global", "wie global", "comme global", "跟随全局")
            ORIGINAL -> L10n.t("обычная", "original", "original", "original", "originale", "原始")
            MONOCHROME -> L10n.t("монохром", "monochrome", "monocromo", "monochrom", "monochrome", "单色")
            MONOCHROME_FORCED -> L10n.t("принуд. монохром", "force mono", "mono forzado", "zwangs-mono", "mono forcé", "强制单色")
            ONLINE_PACK -> L10n.t("онлайн-пак", "online pack", "pack online", "online-paket", "pack en ligne", "在线图标包")
            CUSTOM -> L10n.t("своя картинка", "custom image", "imagen propia", "eigenes bild", "image perso", "自定义图片")
        }

    companion object {
        fun parseLegacy(raw: String?): AppIconOverrideMode = when (raw) {
            "ORIGINAL" -> ORIGINAL
            "MONOCHROME", "MONOCHROME_NATIVE" -> MONOCHROME
            "MONOCHROME_FORCED" -> MONOCHROME_FORCED
            "ONLINE_PACK" -> ONLINE_PACK
            "CUSTOM" -> CUSTOM
            else -> INHERIT
        }
    }
}

data class AppIconOverride(
    val mode: AppIconOverrideMode = AppIconOverrideMode.INHERIT,
    val customPath: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("mode", mode.name)
        put("customPath", customPath)
    }

    companion object {
        fun fromJson(obj: JSONObject): AppIconOverride = AppIconOverride(
            mode = AppIconOverrideMode.parseLegacy(obj.optString("mode")),
            customPath = obj.optString("customPath", "")
        )
    }
}

data class PinnedShortcutEntry(
    val id: String,
    val packageName: String,
    val label: String,
    val userSerial: Long = 0L,
    val iconPath: String = ""
) {
    val key: String get() = "shortcut:$packageName:$id:$userSerial"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("packageName", packageName)
        put("label", label)
        put("userSerial", userSerial)
        put("iconPath", iconPath)
    }

    companion object {
        fun fromJson(obj: JSONObject): PinnedShortcutEntry = PinnedShortcutEntry(
            id = obj.optString("id", ""),
            packageName = obj.optString("packageName", ""),
            label = obj.optString("label", ""),
            userSerial = obj.optLong("userSerial", 0L),
            iconPath = obj.optString("iconPath", "")
        )
    }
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
    val boardColumns: Int = 4,
    val boardCardHeightDp: Int = 124,
    val boardGapDp: Int = 6,
    val showBoardAddButton: Boolean = true,
    val pinnedColumns: Int = 1,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val homeSpacerEnabled: Boolean = false,
    val homeSpacerHeightPct: Int = 25,
    val appIconPosition: AppIconPosition = AppIconPosition.OFF,
    val appIconMode: AppIconMode = AppIconMode.ORIGINAL,
    val appIconNativeFallbackForced: Boolean = true,
    val appIconForceAllMono: Boolean = false,
    val appIconOnlinePack: OnlineIconPack = OnlineIconPack.LAWNICONS,
    val appIconUseAccent: Boolean = false,
    val overlayOpacity: Float = 0.88f
)

enum class WidgetSpan(val label: String, val colSpan: Int, val rowSpan: Int, val halfSlots: Int) {
    HALF_BY_HALF("1×1", 1, 1, 1),
    ONE_BY_HALF("2×1", 2, 1, 2),
    ONE_BY_ONE("2×2", 2, 2, 2),
    TWO_BY_ONE("4×2", 4, 2, 4),
    ONE_BY_TWO("2×4", 2, 4, 4),
    TWO_BY_TWO("4×4", 4, 4, 8);

    val slotWeight: Int get() = (halfSlots + 1) / 2

    companion object {
        fun fromDimensions(cols: Int, rows: Int): WidgetSpan = when {
            cols <= 1 && rows <= 1 -> HALF_BY_HALF
            cols <= 2 && rows <= 1 -> ONE_BY_HALF
            cols <= 2 && rows <= 2 -> ONE_BY_ONE
            cols >= 3 && rows <= 2 -> TWO_BY_ONE
            cols <= 2 && rows >= 3 -> ONE_BY_TWO
            else -> TWO_BY_TWO
        }
    }
}

enum class WidgetPlacement {
    MINI,       // Up to 6 compact cards at top of Home
    BOARD,      // Dedicated scrollable 2-column widget board page
    FULLSCREEN  // Full-bleed carousel page
}

enum class WidgetKind {
    CLOCK,
    BATTERY,
    NOTE,
    TIMER,
    PHOTO,
    MEDIA,
    AI_CHAT,
    SYSTEM_WIDGET,
    APP_GRID,
    GOOGLE_SEARCH,
    WEATHER,
    CALENDAR_GRID,
    SCREEN_TIME,
    CHECKLIST,
    MUSIC_HUB,
    GALLERY,
    CALENDAR,
    NOTES_HUB,
    HTML_CUSTOM;

    val label: String
        get() = L10n.kindLabel(this).replaceFirstChar { it.titlecase(L10n.locale()) }
}

data class AppFolder(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val packages: List<String> = emptyList(),
    val columns: Int = 1,
    val icon: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("packages", JSONArray(packages))
        put("columns", columns.coerceIn(1, 3))
        put("icon", icon)
    }

    companion object {
        fun fromJson(obj: JSONObject): AppFolder {
            val arr = obj.optJSONArray("packages") ?: JSONArray()
            val pkgs = List(arr.length()) { arr.optString(it, "") }.filter { it.isNotBlank() }.distinct()
            return AppFolder(
                id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                name = obj.optString("name", "Папка"),
                packages = pkgs,
                columns = obj.optInt("columns", 1).coerceIn(1, 3),
                icon = obj.optString("icon", "")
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
    val spanCols: Int = span.colSpan,
    val spanRows: Int = span.rowSpan,
    val appWidgetId: Int = -1,
    val batteryFillSide: BatteryFillSide = BatteryFillSide.RIGHT,
    val folderColumns: Int = 2,
    val folderExpandable: Boolean = true,
    val folderPreviewMode: FolderPreviewMode = FolderPreviewMode.PREVIEW_LIST,
    val folderIcon: String = "",
    val weatherCity: String = "",
    val weatherLat: Double = Double.NaN,
    val weatherLon: Double = Double.NaN,
    val weatherUseLocation: Boolean = false
) {
    val effectiveCols: Int get() = spanCols.coerceIn(1, 4)
    val effectiveRows: Int get() = spanRows.coerceIn(1, 4)
    val slotUnits: Int get() = effectiveCols * effectiveRows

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
        put("spanCols", effectiveCols)
        put("spanRows", effectiveRows)
        put("appWidgetId", appWidgetId)
        put("batteryFillSide", batteryFillSide.name)
        put("folderColumns", folderColumns.coerceIn(1, 3))
        put("folderExpandable", folderExpandable)
        put("folderPreviewMode", folderPreviewMode.name)
        put("folderIcon", folderIcon)
        put("weatherCity", weatherCity)
        if (!weatherLat.isNaN()) put("weatherLat", weatherLat)
        if (!weatherLon.isNaN()) put("weatherLon", weatherLon)
        put("weatherUseLocation", weatherUseLocation)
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
            val parsedSpan = runCatching { WidgetSpan.valueOf(obj.optString("span")) }
                .getOrDefault(WidgetSpan.ONE_BY_ONE)
            val parsedCols = if (obj.has("spanCols")) obj.optInt("spanCols", parsedSpan.colSpan).coerceIn(1, 4) else parsedSpan.colSpan
            val parsedRows = if (obj.has("spanRows")) obj.optInt("spanRows", parsedSpan.rowSpan).coerceIn(1, 4) else parsedSpan.rowSpan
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
                span = parsedSpan,
                spanCols = parsedCols,
                spanRows = parsedRows,
                appWidgetId = obj.optInt("appWidgetId", -1),
                batteryFillSide = runCatching { BatteryFillSide.valueOf(obj.optString("batteryFillSide")) }
                    .getOrDefault(BatteryFillSide.RIGHT),
                folderColumns = obj.optInt("folderColumns", 2).coerceIn(1, 3),
                folderExpandable = obj.optBoolean("folderExpandable", true),
                folderPreviewMode = runCatching { FolderPreviewMode.valueOf(obj.optString("folderPreviewMode")) }
                    .getOrDefault(FolderPreviewMode.PREVIEW_LIST),
                folderIcon = obj.optString("folderIcon", ""),
                weatherCity = obj.optString("weatherCity", ""),
                weatherLat = if (obj.has("weatherLat")) obj.optDouble("weatherLat", Double.NaN) else Double.NaN,
                weatherLon = if (obj.has("weatherLon")) obj.optDouble("weatherLon", Double.NaN) else Double.NaN,
                weatherUseLocation = obj.optBoolean("weatherUseLocation", false)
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
    val isWorkProfile: Boolean = false,
    val shortcutId: String = ""
) {
    /** Stable key preserving primary-profile compatibility (bare packageName) while distinguishing multi-user profiles & shortcuts. */
    val key: String
        get() = when {
            shortcutId.isNotBlank() -> "shortcut:$packageName:$shortcutId:$userSerial"
            userSerial == 0L -> packageName
            else -> "$packageName|$userSerial"
        }

    companion object {
        fun parseKey(raw: String): Pair<String, Long> {
            val trimmed = raw.trim()
            val idx = trimmed.lastIndexOf('|')
            if (idx > 0) {
                val serial = trimmed.substring(idx + 1).toLongOrNull()
                if (serial != null) return trimmed.substring(0, idx) to serial
            }
            return trimmed to 0L
        }
    }
}

data class ChatMessage(
    val role: String,
    val content: String
)

data class TimerState(
    val endTimeMs: Long = 0L,
    val pausedRemainingMs: Long = 0L,
    val isRunning: Boolean = false
)

data class MediaSessionSummary(
    val packageName: String,
    val title: String,
    val isPlaying: Boolean
)

data class MediaState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val packageName: String = "",
    val hasSession: Boolean = false,
    val albumArt: android.graphics.Bitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val positionUpdateTimeMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val sessions: List<MediaSessionSummary> = emptyList()
) {
    fun estimatedPositionMs(nowElapsedRealtimeMs: Long): Long {
        if (durationMs <= 0L) return positionMs.coerceAtLeast(0L)
        if (!isPlaying || positionUpdateTimeMs <= 0L) return positionMs.coerceIn(0L, durationMs)
        val delta = ((nowElapsedRealtimeMs - positionUpdateTimeMs).coerceAtLeast(0L) * playbackSpeed).toLong()
        return (positionMs + delta).coerceIn(0L, durationMs)
    }
}

enum class AiIconPreset {
    AUTO,
    APERTURA,
    OPENAI,
    GEMINI,
    CLAUDE,
    OPENROUTER,
    OLLAMA,
    CUSTOM;

    val label: String
        get() = when (this) {
            AUTO -> L10n.t("авто", "auto", "auto", "auto", "auto", "自动")
            APERTURA -> "Apertura"
            OPENAI -> "OpenAI"
            GEMINI -> "Gemini"
            CLAUDE -> "Claude"
            OPENROUTER -> "OpenRouter"
            OLLAMA -> "Ollama"
            CUSTOM -> L10n.t("своя", "custom", "propio", "eigenes", "perso", "自定义")
        }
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
