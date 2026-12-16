package dev.qualbyy.drdlauncher.ui

import dev.qualbyy.drdlauncher.data.AppLanguage
import java.util.Locale

/**
 * Lightweight zero-dependency multi-language strings for Apertura (RU, EN, ES, DE, FR, ZH).
 */
object L10n {
    @Volatile
    private var activeCode: String = "ru"

    fun apply(language: AppLanguage) {
        activeCode = when (language) {
            AppLanguage.SYSTEM -> {
                val sys = Locale.getDefault().language.lowercase(Locale.US)
                if (sys in setOf("ru", "en", "es", "de", "fr", "zh")) sys else "en"
            }
            else -> language.code
        }
    }

    fun currentCode(): String = activeCode

    fun locale(): Locale = when (activeCode) {
        "ru" -> Locale("ru")
        "es" -> Locale("es")
        "de" -> Locale("de")
        "fr" -> Locale("fr")
        "zh" -> Locale.SIMPLIFIED_CHINESE
        else -> Locale.ENGLISH
    }

    fun t(ru: String, en: String, es: String = en, de: String = en, fr: String = en, zh: String = en): String =
        when (activeCode) {
            "ru" -> ru
            "es" -> es
            "de" -> de
            "fr" -> fr
            "zh" -> zh
            else -> en
        }

    // Core chrome
    val close get() = t("закрыть", "close", "cerrar", "schließen", "fermer", "关闭")
    val back get() = t("← назад", "← back", "← atrás", "← zurück", "← retour", "← 返回")
    val save get() = t("сохранить", "save", "guardar", "speichern", "enregistrer", "保存")
    val cancel get() = t("отмена", "cancel", "cancelar", "abbrechen", "annuler", "取消")
    val delete get() = t("удалить", "delete", "eliminar", "löschen", "supprimer", "删除")
    val duplicate get() = t("дублировать", "duplicate", "duplicar", "duplizieren", "dupliquer", "复制")
    val done get() = t("готово", "done", "listo", "fertig", "terminé", "完成")
    val on get() = t("вкл", "on", "sí", "an", "activé", "开")
    val off get() = t("выкл", "off", "no", "aus", "désactivé", "关")
    val configure get() = t("настроить", "configure", "configurar", "anpassen", "configurer", "设置")
    val settings get() = t("настройки", "settings", "ajustes", "einstellungen", "paramètres", "设置")
    val clear get() = t("очистить", "clear", "limpiar", "leeren", "effacer", "清除")
    val send get() = t("отправить", "send", "enviar", "senden", "envoyer", "发送")
    val copied get() = t("скопировано", "copied", "copiado", "kopiert", "copié", "已复制")
    val reset get() = t("сбросить", "reset", "restablecer", "zurücksetzen", "réinitialiser", "重置")
    val help get() = t("справка", "info", "info", "info", "aide", "帮助")

    // Widget kinds & studio labels
    fun kindLabel(kind: dev.qualbyy.drdlauncher.data.WidgetKind): String = when (kind) {
        dev.qualbyy.drdlauncher.data.WidgetKind.CLOCK -> t("часы", "clock", "reloj", "uhr", "horloge", "时钟")
        dev.qualbyy.drdlauncher.data.WidgetKind.BATTERY -> t("батарея", "battery", "batería", "akku", "batterie", "电池")
        dev.qualbyy.drdlauncher.data.WidgetKind.NOTE -> t("заметка", "note", "nota", "notiz", "note", "便签")
        dev.qualbyy.drdlauncher.data.WidgetKind.TIMER -> t("фокус-таймер", "focus timer", "temporizador", "fokus-timer", "minuteur", "专注计时")
        dev.qualbyy.drdlauncher.data.WidgetKind.PHOTO -> t("фото", "photo", "foto", "foto", "photo", "照片")
        dev.qualbyy.drdlauncher.data.WidgetKind.MEDIA -> t("сейчас играет", "now playing", "reproduciendo", "wiedergabe", "lecture", "正在播放")
        dev.qualbyy.drdlauncher.data.WidgetKind.AI_CHAT -> t("ai-экран", "ai screen", "pantalla ai", "ki-bildschirm", "écran ia", "AI 屏幕")
        dev.qualbyy.drdlauncher.data.WidgetKind.SYSTEM_WIDGET -> t("системный виджет", "system widget", "widget sistema", "system-widget", "widget système", "系统小部件")
        dev.qualbyy.drdlauncher.data.WidgetKind.APP_GRID -> t("папка приложений", "app folder", "carpeta apps", "app-ordner", "dossier apps", "应用文件夹")
        dev.qualbyy.drdlauncher.data.WidgetKind.GOOGLE_SEARCH -> t("поиск google", "google search", "búsqueda google", "google-suche", "recherche google", "Google 搜索")
        dev.qualbyy.drdlauncher.data.WidgetKind.WEATHER -> t("погода", "weather", "clima", "wetter", "météo", "天气")
        dev.qualbyy.drdlauncher.data.WidgetKind.CALENDAR_GRID -> t("календарь-сетка", "calendar grid", "calendario", "kalender-raster", "calendrier grille", "月历网格")
        dev.qualbyy.drdlauncher.data.WidgetKind.SCREEN_TIME -> t("экранное время", "screen time", "tiempo de pantalla", "bildschirmzeit", "temps d'écran", "屏幕时间")
        dev.qualbyy.drdlauncher.data.WidgetKind.CHECKLIST -> t("чеклист", "checklist", "lista", "checkliste", "liste", "清单")
        dev.qualbyy.drdlauncher.data.WidgetKind.MUSIC_HUB -> t("музыка", "music", "música", "musik", "musique", "音乐")
        dev.qualbyy.drdlauncher.data.WidgetKind.GALLERY -> t("галерея", "gallery", "galería", "galerie", "galerie", "相册")
        dev.qualbyy.drdlauncher.data.WidgetKind.CALENDAR -> t("календарь", "calendar", "calendario", "kalender", "calendrier", "日历")
        dev.qualbyy.drdlauncher.data.WidgetKind.NOTES_HUB -> t("заметки", "notes", "notas", "notizen", "notes", "笔记")
        dev.qualbyy.drdlauncher.data.WidgetKind.HTML_CUSTOM -> t("кастомный", "custom", "personalizado", "benutzerdef.", "personnalisé", "自定义")
    }

    val gesturesSection get() = t("жесты", "gestures", "gestos", "gesten", "gestes", "手势")
    val doubleTapLabel get() = t("двойной тап по экрану", "double tap on screen", "doble toque", "doppeltippen", "double appui", "双击屏幕")
    val swipeDownLabel get() = t("свайп вниз на главном", "swipe down on home", "deslizar abajo", "nach unten wischen", "glisser vers le bas", "主页下滑")
    val appTextSizeLabel get() = t("размер текста приложений", "app text size", "tamaño de texto", "schriftgröße", "taille du texte", "应用字体大小")
    val miniWidgetsCountLabel get() = t("мини-виджетов на главном", "home mini widgets", "mini widgets", "mini-widgets", "mini widgets", "主页小部件数")
    val pinnedColsLabel get() = t("колонки избранного", "pinned columns", "columnas fijadas", "spalten", "colonnes épinglées", "固定列数")
    val pinnedOrderLabel get() = t("порядок избранного", "pinned order", "orden fijado", "reihenfolge", "ordre épinglé", "固定顺序")
    val homeFoldersLabel get() = t("папки на главном", "home folders", "carpetas", "ordner", "dossiers", "主页文件夹")
    val fontSection get() = t("шрифт", "font", "fuente", "schriftart", "police", "字体")
    val accentSection get() = t("акцент", "accent", "acento", "akzent", "accent", "强调色")
    val surfaceSection get() = t("поверхность мини-виджетов", "widget surface", "superficie", "oberfläche", "surface", "小部件材质")
    val contrastSection get() = t("контраст текста", "text contrast", "contraste", "kontrast", "contraste", "文字对比度")
    val showStatusBarLabel get() = t("показывать строку состояния", "show status bar", "mostrar barra estado", "statusleiste zeigen", "afficher barre d'état", "显示状态栏")
    val iconForceAllMono get() = t("принуд. монохром для всех", "force monochrome for all", "forzar monocromo en todas", "monochrom für alle erzwingen", "monochrome forcé pour tout", "全部强制单色")
    val customWidgetInfoTitle get() = t("как писать кастомные виджеты", "custom widget guide", "guía de widgets", "anleitung für widgets", "guide widgets perso", "自定义小部件指南")
    val customWidgetInfoBtn get() = t("? справка: на чём писать", "? info: how to write widgets", "? guía de código", "? info: wie man widgets schreibt", "? aide : écrire un widget", "? 帮助：如何编写")
    val customWidgetInfoBody get() = t(
        "Кастомные виджеты пишутся на обычном HTML5 + CSS3 + JavaScript и выполняются в локальном WebView поверх обоев.\n\n" +
            "1. CSS-токены темы Apertura (подключаются автоматически):\n" +
            "• var(--drd-ink) — основной текст\n" +
            "• var(--drd-ink-2) / var(--drd-ink-3) — вторичный / приглушённый\n" +
            "• var(--drd-accent) — акцентный цвет\n" +
            "• var(--drd-surface) / var(--drd-border) — фон карточки / линия\n" +
            "• var(--drd-font-display) / var(--drd-font-ui) / var(--drd-font-mono)\n" +
            "• var(--drd-safe-top) / var(--drd-safe-bottom) — безопасные отступы\n\n" +
            "2. Нативный JS-мост window.DRD:\n" +
            "• DRD.getBattery() — заряд и статус\n" +
            "• DRD.getMedia() / mediaPlayPause() / mediaNext() / mediaPrev()\n" +
            "• DRD.getWeather() — кэш погоды (температура, прогноз)\n" +
            "• DRD.getScreenTime() — экранное время за сегодня и топ приложений\n" +
            "• DRD.getCalendarEvents(days) — ближайшие события календаря\n" +
            "• DRD.getChecklist(id) / toggleChecklistItem(id, idx)\n" +
            "• DRD.convert(query) — калькулятор, валюты и единицы\n" +
            "• DRD.getNotificationsCount() — непрочитанные уведомления\n" +
            "• DRD.getApps() / DRD.findApp(q)\n" +
            "• DRD.launchApp(pkg) / DRD.launchAppByName(q)\n" +
            "• DRD.openUrl(url) — открыть внешнюю ссылку в браузере\n" +
            "• DRD.getStorage(k) / DRD.setStorage(k, v)\n" +
            "• DRD.copyToClipboard(text) / DRD.showNotice(text)\n" +
            "• DRD.haptic() — тактильный отклик\n" +
            "• DRD.askAI(prompt, cbName) — запрос к AI\n\n" +
            "Совет: держи background: transparent на body, чтобы были видны обои.",
        "Custom widgets use standard HTML5 + CSS3 + JavaScript running inside a local WebView over your wallpaper.\n\n" +
            "1. Auto-injected Apertura CSS tokens:\n" +
            "• var(--drd-ink) — primary ink\n" +
            "• var(--drd-ink-2) / var(--drd-ink-3) — secondary / muted\n" +
            "• var(--drd-accent) — active accent color\n" +
            "• var(--drd-surface) / var(--drd-border) — card fill / hairline\n" +
            "• var(--drd-font-display) / var(--drd-font-ui) / var(--drd-font-mono)\n" +
            "• var(--drd-safe-top) / var(--drd-safe-bottom) — safe insets\n\n" +
            "2. Native JS bridge window.DRD:\n" +
            "• DRD.getBattery() — battery level & charging\n" +
            "• DRD.getMedia() / mediaPlayPause() / mediaNext() / mediaPrev()\n" +
            "• DRD.getWeather() — cached weather snapshot\n" +
            "• DRD.getScreenTime() — today's screen time & top apps\n" +
            "• DRD.getCalendarEvents(days) — upcoming calendar events\n" +
            "• DRD.getChecklist(id) / toggleChecklistItem(id, idx)\n" +
            "• DRD.convert(query) — math, currency & unit converter\n" +
            "• DRD.getNotificationsCount() — unread notification counts\n" +
            "• DRD.getApps() / DRD.findApp(q)\n" +
            "• DRD.launchApp(pkg) / DRD.launchAppByName(q)\n" +
            "• DRD.openUrl(url) — open external link in browser\n" +
            "• DRD.getStorage(k) / DRD.setStorage(k, v)\n" +
            "• DRD.copyToClipboard(text) / DRD.showNotice(text)\n" +
            "• DRD.haptic() — tactile tick\n" +
            "• DRD.askAI(prompt, cbName) — query configured AI\n\n" +
            "Tip: keep body background transparent so your wallpaper shows through."
    )

    // Pivot tabs
    val tabHome get() = t("главная", "home", "inicio", "start", "accueil", "主页")
    val tabStyle get() = t("стиль", "style", "estilo", "stil", "style", "样式")
    val tabWallpaper get() = t("обои", "wallpaper", "fondo", "hintergrund", "fond", "壁纸")
    val tabWidgets get() = t("виджеты", "widgets", "widgets", "widgets", "widgets", "小部件")
    val tabAi get() = t("ai", "ai", "ai", "ki", "ia", "ai")
    val tabSystem get() = t("система", "system", "sistema", "system", "système", "系统")

    // Common actions & drawer
    val newWidget get() = t("+ новый виджет", "+ new widget", "+ nuevo widget", "+ neues widget", "+ nouveau widget", "+ 新建小部件")
    val createWidget get() = t("+ создать виджет", "+ create widget", "+ crear widget", "+ widget erstellen", "+ créer widget", "+ 创建小部件")
    val appsTitle get() = t("приложения", "apps", "aplicaciones", "apps", "applications", "应用")
    val searchHint get() = t("поиск приложений...", "search apps...", "buscar apps...", "apps suchen...", "rechercher...", "搜索应用...")
    val drawerHint get() = t("тап — открыть · удержание — действия", "tap — open · hold — actions", "toca — abrir · mantén — acciones", "tippen — öffnen · halten — aktionen", "toucher — ouvrir · maintenir — actions", "点击打开 · 长按操作")
    val calcTapCopy get() = t("тап — копировать", "tap to copy", "toca para copiar", "tippen zum kopieren", "toucher pour copier", "点击复制")
    val askAiPrefix get() = t("→ спросить у AI", "→ ask AI", "→ preguntar a IA", "→ KI fragen", "→ demander à l'IA", "→ 询问 AI")
    val searchWebPrefix get() = t("→ искать в браузере", "→ search web", "→ buscar en la web", "→ im Web suchen", "→ rechercher sur le web", "→ 网页搜索")
    val workTag get() = t("раб", "work", "trab", "arbeit", "pro", "工作")
    val editMenu get() = t("меню", "menu", "menú", "menü", "menu", "菜单")
    val confirmShort get() = t("точно?", "sure?", "¿seguro?", "sicher?", "sûr ?", "确定？")
    val homeHintShade get() = t("шторка", "shade", "panel", "leiste", "volet", "通知栏")
    val homeHintMenu get() = t("меню", "menu", "menú", "menü", "menu", "菜单")
    val homeHintApps get() = t("приложения", "apps", "apps", "apps", "apps", "应用")
    val toastExportedHtml get() = t("виджет экспортирован", "widget exported", "widget exportado", "widget exportiert", "widget exporté", "小部件已导出")
    val toastExportHtmlFail get() = t("не удалось сохранить .html", "failed to save .html", "error al guardar .html", ".html speichern fehlgeschlagen", "échec de sauvegarde .html", "无法保存 .html")
    val toastBackupSaved get() = t("бэкап сохранён", "backup saved", "copia guardada", "backup gespeichert", "sauvegarde enregistrée", "备份已保存")
    val toastSaveFail get() = t("не удалось сохранить файл", "failed to save file", "error al guardar", "speichern fehlgeschlagen", "échec de sauvegarde", "保存文件失败")
    val toastReadFail get() = t("не удалось прочитать файл", "failed to read file", "error al leer archivo", "lesen fehlgeschlagen", "échec de lecture", "读取文件失败")
    val toastBackupRestored get() = t("бэкап восстановлен", "backup restored", "copia restaurada", "backup wiederhergestellt", "sauvegarde restaurée", "备份已恢复")
    val toastBackupError get() = t("ошибка бэкапа", "backup error", "error de copia", "backup-fehler", "erreur de sauvegarde", "备份错误")
    val toastNoSysWidgets get() = t("системных виджетов не найдено", "no system widgets found", "sin widgets del sistema", "keine system-widgets gefunden", "aucun widget système trouvé", "未找到系统小部件")
    val toastBindWidgetFail get() = t("не удалось привязать виджет", "failed to bind widget", "error al vincular widget", "widget-bindung fehlgeschlagen", "échec de liaison du widget", "绑定小部件失败")
    val toastIconFail get() = t("не удалось импортировать иконку", "failed to import icon", "error al importar icono", "icon-import fehlgeschlagen", "échec d'import d'icône", "导入图标失败")
    val toastShortcutAdded get() = t("ярлык добавлен", "shortcut added", "acceso añadido", "verknüpfung hinzugefügt", "raccourci ajouté", "快捷方式已添加")

    // App actions
    val appKicker get() = t("ПРИЛОЖЕНИЕ", "APP", "APLICACIÓN", "APP", "APPLICATION", "应用")
    val folderKicker get() = t("ПАПКА", "FOLDER", "CARPETA", "ORDNER", "DOSSIER", "文件夹")
    val quickActions get() = t("быстрые действия", "quick actions", "acciones rápidas", "schnellaktionen", "actions rapides", "快捷操作")
    val rename get() = t("переименовать", "rename", "renombrar", "umbenennen", "renommer", "重命名")
    val renameHint get() = t("своё имя (пусто — сбросить)", "custom name (empty to reset)", "nombre propio (vacío = restablecer)", "eigener name (leer = zurücksetzen)", "nom personnalisé (vide = réinitialiser)", "自定义名称（留空重置）")
    val moveUp get() = t("поднять выше", "move up", "subir", "nach oben", "monter", "上移")
    val moveDown get() = t("опустить ниже", "move down", "bajar", "nach unten", "descendre", "下移")
    val pinToHome get() = t("закрепить на главном", "pin to home", "fijar en inicio", "an start anheften", "épingler à l'accueil", "固定到主页")
    val unpinFromHome get() = t("открепить с главного", "unpin from home", "quitar de inicio", "von start lösen", "détacher de l'accueil", "取消固定")
    val hideFromList get() = t("скрыть из списка", "hide from list", "ocultar de la lista", "aus liste ausblenden", "masquer de la liste", "从列表隐藏")
    val appInfo get() = t("о приложении", "app info", "info de la app", "app-info", "infos sur l'app", "应用信息")
    val uninstallApp get() = t("удалить приложение", "uninstall app", "desinstalar app", "app deinstallieren", "désinstaller l'app", "卸载应用")
    val appIcon get() = t("иконка приложения", "app icon", "icono de la app", "app-symbol", "icône de l'app", "应用图标")

    // Settings sections
    val homeAlignment get() = t("выравнивание списка", "list alignment", "alineación", "ausrichtung", "alignement", "列表对齐")
    val homeSpacerSection get() = t("центральный разделитель", "center spacer", "espaciador central", "mittelabstand", "espace central", "居中留白")
    val homeSpacerToggle get() = t("пустое место по центру", "center empty space", "espacio central", "platz in der mitte", "espace vide central", "居中留白区域")
    val homeSpacerHeight get() = t("высота разделителя", "spacer height", "altura del espaciador", "abstandshöhe", "hauteur de l'espace", "留白高度")
    val appIconsSection get() = t("иконки приложений", "app icons", "iconos de apps", "app-symbole", "icônes d'apps", "应用图标")
    val iconPosition get() = t("положение иконок", "icon position", "posición", "position", "position", "图标位置")
    val iconStyle get() = t("стиль иконок", "icon style", "estilo de iconos", "symbolstil", "style d'icônes", "图标样式")
    val iconFallbackForced get() = t("принуд. монохром для остальных", "force monochrome fallback", "monocromo forzado si falta", "monochrom erzwingen (fallback)", "monochrome forcé si absent", "无原生单色时强制单色")
    val iconUseAccent get() = t("акцентный цвет иконок", "tint icons with accent", "color de acento", "akzentfarbe verwenden", "couleur d'accent", "使用强调色")
    val onlinePack get() = t("онлайн-пак иконок", "online icon pack", "paquete online", "online-icon-paket", "pack en ligne", "在线图标包")
    val syncIconIndex get() = t("обновить индекс иконок", "sync icon index", "sincronizar índice", "index aktualisieren", "mettre à jour l'index", "同步图标索引")

    // System & About
    val languageSection get() = t("язык интерфейса", "language", "idioma", "sprache", "langue", "语言")
    val aboutSection get() = t("о приложении", "about", "acerca de", "über", "à propos", "关于")
    val aboutSubtitle get() = t("минималистичный лаунчер · автор qualby", "minimalist launcher · by qualby", "launcher minimalista · por qualby", "minimalistischer launcher · von qualby", "lanceur minimaliste · par qualby", "极简启动器 · qualby 制作")
    val telegramLabel get() = "Telegram"
    val githubLabel get() = "GitHub"
    val openLinkSub get() = t("открыть ссылку", "open link", "abrir enlace", "link öffnen", "ouvrir le lien", "打开链接")

    // Widget runtime strings
    val charging get() = t("зарядка", "charging", "cargando", "lädt", "en charge", "充电中")
    val battery get() = t("батарея", "battery", "batería", "akku", "batterie", "电池")
    val timerFocus get() = t("фокус", "focus", "enfoque", "fokus", "focus", "专注")
    val timerPaused get() = t("пауза", "paused", "pausa", "pause", "pause", "暂停")
    val timerStart get() = t("старт", "start", "iniciar", "start", "démarrer", "开始")
    val timerDone get() = t("готово", "done", "listo", "fertig", "terminé", "完成")
    val timerReset get() = t("· сброс", "· reset", "· reiniciar", "· zurücksetzen", "· réinitialiser", "· 重置")
    val mediaSilence get() = t("тишина", "nothing playing", "sin música", "keine wiedergabe", "aucune lecture", "无播放")
    val mediaHint get() = t("включи музыку в плеере", "start playback in a player", "inicia un reproductor", "musik im player starten", "lancez un lecteur", "请在播放器中开始播放")
    val mediaAccessTitle get() = t("доступ к плееру", "media access", "acceso multimedia", "medienzugriff", "accès média", "媒体权限")
    val mediaAccessHint get() = t("тапни — разрешить уведомления", "tap to allow notifications", "toca para permitir notificaciones", "tippen für benachrichtigungen", "touchez pour autoriser", "点击开启通知权限")
    val weatherTapCity get() = t("тапни — выбери город", "tap to pick city", "toca para elegir ciudad", "tippen — stadt wählen", "touchez — choisir la ville", "点击选择城市")
    val weatherLoading get() = t("обновляю погоду...", "loading weather...", "cargando clima...", "wetter wird geladen...", "chargement météo...", "加载天气...")
    val weatherFeels get() = t("ощущается", "feels like", "sensación", "gefühlt", "ressenti", "体感")
    val weatherWind get() = t("ветер", "wind", "viento", "wind", "vent", "风速")
    val weatherNearby get() = t("рядом", "nearby", "cerca", "in der nähe", "à proximité", "附近")
    val weatherDefault get() = t("погода", "weather", "clima", "wetter", "météo", "天气")
    val folderEmpty get() = t("в папке пока нет приложений", "no apps in folder yet", "sin apps en la carpeta", "noch keine apps im ordner", "aucune app dans ce dossier", "文件夹暂无应用")
    val folderDefault get() = t("папка", "folder", "carpeta", "ordner", "dossier", "文件夹")
    val notePlaceholder get() = t("тапни, чтобы записать мысль", "tap to write a note", "toca para escribir una nota", "tippen für eine notiz", "touchez pour écrire", "点击记录想法")
    val photoPlaceholder get() = t("тапни — выбери фото", "tap to pick a photo", "toca para elegir foto", "tippen — foto wählen", "touchez — choisir photo", "点击选择照片")
    val sysWidgetPlaceholder get() = t("тапни — выбери системный виджет", "tap to pick system widget", "toca para elegir widget", "tippen — system-widget wählen", "touchez — choisir widget", "点击选择系统小部件")
    val appGridPlaceholder get() = t("тапни — выбери приложения", "tap to pick apps", "toca para elegir apps", "tippen — apps wählen", "touchez — choisir apps", "点击选择应用")
    val untitled get() = t("без названия", "untitled", "sin título", "ohne titel", "sans titre", "无标题")
    val moreLabel get() = t("ещё", "more", "más", "mehr", "plus", "更多")
    val aiInputHint get() = t("запрос к ai или идея виджета...", "ask ai or describe a widget...", "pregunta a la ia o pide un widget...", "ki fragen oder widget beschreiben...", "demander à l'ia ou décrire un widget...", "向 AI 提问或描述小部件...")
    val aiBuildWidget get() = t("создать виджет", "build widget", "crear widget", "widget bauen", "créer widget", "生成小部件")
    val aiDescribeWidgetToast get() = t("опиши виджет в поле выше", "describe the widget above", "describe el widget arriba", "beschreibe das widget oben", "décrivez le widget ci-dessus", "请在上方描述小部件")
    val aiGreetingNoKey get() = t(
        "укажи свой api-ключ (openrouter, openai, gemini, ollama) через «настройки» сверху.\n\nздесь можно общаться с моделью с сохранением контекста или сгенерировать новый виджет в стиле Apertura.",
        "set your api key (openrouter, openai, gemini, ollama) in settings above.\n\nchat with context or generate a new Apertura-styled widget here."
    )
    val aiGreetingReady get() = t(
        "спроси что угодно — или опиши виджет, который хочешь добавить на экран. тап по ответу копирует текст.",
        "ask anything — or describe a widget to add to your screen. tap a reply to copy."
    )
    val notifEnabledSub get() = t("разрешён · работают точки и виджет музыки", "granted · badges & media widget active", "permitido · insignias y música activos", "erlaubt · punkte & musik-widget aktiv", "autorisé · badges et média actifs", "已授权 · 角标与媒体小部件可用")
    val notifDisabledSub get() = t("выключен · нажми, чтобы включить", "disabled · tap to enable", "desactivado · toca para activar", "aus · tippen zum aktivieren", "désactivé · toucher pour activer", "未开启 · 点击授权")
    val pressAgainConfirm get() = t("нажми ещё раз для подтверждения", "tap again to confirm", "toca de nuevo para confirmar", "nochmal tippen zum bestätigen", "touchez encore pour confirmer", "再次点击确认")
    val copySuffix get() = t("копия", "copy", "copia", "kopie", "copie", "副本")
    val removeShortcut get() = t("удалить ярлык", "remove shortcut", "quitar acceso", "verknüpfung entfernen", "supprimer raccourci", "移除快捷方式")

    // Widget studio & AI feedback
    val studioKicker get() = t("СТУДИЯ ВИДЖЕТОВ", "WIDGET STUDIO", "ESTUDIO DE WIDGETS", "WIDGET-STUDIO", "STUDIO WIDGETS", "小部件工作室")
    val studioNew get() = t("новый виджет", "new widget", "nuevo widget", "neues widget", "nouveau widget", "新建小部件")
    val studioEdit get() = t("виджет", "widget", "widget", "widget", "widget", "小部件")
    val tapAction get() = t("действие по тапу", "tap action", "acción al tocar", "tipp-aktion", "action au toucher", "点击操作")
    val defaultAction get() = t("по умолчанию", "default", "predeterminado", "standard", "par défaut", "默认")
    val refineWithAi get() = t("изменить через AI", "edit with AI", "editar con IA", "mit KI bearbeiten", "modifier avec IA", "用 AI 修改")
    val generateFromScratch get() = t("сгенерировать с нуля", "generate from scratch", "generar desde cero", "neu generieren", "générer de zéro", "从头生成")
    val aiWorking get() = t("AI генерирует виджет...", "AI is building widget...", "IA generando widget...", "KI erstellt widget...", "L'IA génère le widget...", "AI 正在生成小部件...")
    val aiRefining get() = t("AI применяет правки...", "AI is applying edits...", "IA aplicando cambios...", "KI wendet änderungen an...", "L'IA applique les modifications...", "AI 正在应用修改...")
    val aiWidgetReady get() = t("✓ виджет готов — проверь превью и нажми «сохранить»", "✓ widget ready — check preview and tap save", "✓ widget listo — revisa y guarda", "✓ widget fertig — vorschau prüfen & speichern", "✓ widget prêt — vérifiez et enregistrez", "✓ 小部件已就绪 — 预览后点击保存")
    val aiWidgetRefined get() = t("✓ правки применены — проверь превью", "✓ edits applied — check preview", "✓ cambios aplicados — revisa la vista previa", "✓ änderungen übernommen — vorschau prüfen", "✓ modifications appliquées", "✓ 修改已应用 — 请查看预览")

    // Human-readable AI errors
    fun aiError(code: Int, detail: String): String {
        val clean = detail.trim().take(120)
        val suffix = if (clean.isNotEmpty()) " ($clean)" else ""
        return when (code) {
            400 -> t("некорректный запрос к модели$suffix", "bad request to model$suffix")
            401 -> t("неверный или истёкший API-ключ — проверь настройки AI", "invalid or expired API key — check AI settings")
            402 -> t("недостаточно баланса на аккаунте провайдера", "insufficient provider balance")
            403 -> t("доступ запрещён (проверь ключ, регион или VPN)", "access forbidden (check key or region)")
            404 -> t("модель или адрес API не найдены — проверь имя модели", "model or API endpoint not found")
            408, 504 -> t("сервер AI не успел ответить — попробуй ещё раз", "AI server timed out — please retry")
            429 -> t("превышен лимит запросов — подожди минуту или смени модель", "rate limit reached — wait a moment or switch model")
            500, 502 -> t("временная ошибка на сервере провайдера — повтори позже", "temporary provider server error — try again")
            503 -> t("модель временно перегружена (503) — повтори через пару секунд или выбери другую", "model temporarily overloaded (503) — retry shortly or switch model")
            else -> t("ошибка AI (код $code)$suffix", "AI error ($code)$suffix")
        }
    }

    val aiNoNetwork get() = t("нет соединения с сервером AI — проверь интернет или адрес API", "cannot reach AI server — check internet or API URL")
    val aiTimeout get() = t("истекло время ожидания ответа AI — попробуй снова", "AI response timed out — please retry")
    val aiEmptyResponse get() = t("модель вернула пустой ответ — попробуй переформулировать", "model returned an empty response — try rephrasing")

    // v5.0 Widgets & Native Modules
    val usageAccessTitle get() = t("доступ к статистике", "usage access")
    val usageAccessHint get() = t("тапни — разрешить экранное время", "tap to allow screen time")
    val screenTimeKicker get() = t("экран", "screen")
    val screenTime7d get() = t("экранное время · 7 дней", "screen time · 7 days")
    val screenTimeEmpty get() = t("данных за сегодня пока нет", "no usage data today yet")
    val checklistKicker get() = t("задачи", "tasks")
    val checklistPlaceholder get() = t("тапни — добавить задачу", "tap to add a task")
    val checklistAddHint get() = t("новая задача...", "new task...")
    val modulesSection get() = t("модули apertura", "apertura modules")
    val moduleTag get() = t("экран", "screen")
    val musicTabNow get() = t("сейчас", "now")
    val musicTabTracks get() = t("треки", "tracks")
    val musicTabAlbums get() = t("альбомы", "albums")
    val musicSource get() = t("источник", "source")
    val musicLocal get() = t("локальные", "local")
    val musicGrantAudio get() = t("разрешить доступ к аудио", "allow audio access")
    val musicNoTracks get() = t("локальных аудиофайлов не найдено", "no local audio files found")
    val galleryTabAll get() = t("все", "all")
    val galleryTabCamera get() = t("камера", "camera")
    val galleryTabScreenshots get() = t("скриншоты", "screenshots")
    val galleryAlbums get() = t("альбомы", "albums")
    val galleryGrantPhotos get() = t("разрешить доступ к фото", "allow photo access")
    val galleryNoPhotos get() = t("фотографий не найдено", "no photos found")
    val gallerySetWallpaper get() = t("на обои", "wallpaper")
    val galleryToWidget get() = t("в виджет", "to widget")
    val galleryShare get() = t("поделиться", "share")
    val galleryWallpaperApplied get() = t("обои обновлены", "wallpaper updated")
    val galleryWidgetCreated get() = t("фото-виджет добавлен", "photo widget added")
    val calAddEvent get() = t("+ событие", "+ event")
    val calSync get() = t("синхр.", "sync")
    val calSources get() = t("источники", "sources")
    val calToday get() = t("сегодня", "today")
    val calNoEvents get() = t("нет событий", "no events")
    val calAllDay get() = t("весь день", "all day")
    val notesNewHint get() = t("записать мысль или набросок...", "capture a thought or draft...")
    val notesAdd get() = t("+ заметка", "+ note")
    val notesEmpty get() = t("заметок пока нет", "no notes yet")
    val notesAskAi get() = t("→ спросить AI", "→ ask AI")
    val notesPinHome get() = t("на главный", "pin to home")
}
