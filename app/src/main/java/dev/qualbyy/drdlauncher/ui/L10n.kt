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

    private fun t(ru: String, en: String, es: String, de: String, fr: String, zh: String): String =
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
    val askAiPrefix get() = t("→ спросить у AI", "→ ask AI", "→ preguntar a IA", "→ KI fragen", "→ demander à l'IA", "→ 询问 AI")
    val searchWebPrefix get() = t("→ искать в браузере", "→ search web", "→ buscar en la web", "→ im Web suchen", "→ rechercher sur le web", "→ 网页搜索")
    val workTag get() = t("раб", "work", "trab", "arbeit", "pro", "工作")

    // System & About
    val languageSection get() = t("язык интерфейса", "language", "idioma", "sprache", "langue", "语言")
    val aboutSection get() = t("о приложении", "about", "acerca de", "über", "à propos", "关于")
    val aboutSubtitle get() = t("минималистичный лаунчер · автор qualby", "minimalist launcher · by qualby", "launcher minimalista · por qualby", "minimalistischer launcher · von qualby", "lanceur minimaliste · par qualby", "极简启动器 · qualby 制作")
    val telegramLabel get() = "Telegram"
    val githubLabel get() = "GitHub"
    val openLinkSub get() = t("открыть ссылку", "open link", "abrir enlace", "link öffnen", "ouvrir le lien", "打开链接")

    // Widget studio
    val studioKicker get() = t("СТУДИЯ ВИДЖЕТОВ", "WIDGET STUDIO", "ESTUDIO DE WIDGETS", "WIDGET-STUDIO", "STUDIO WIDGETS", "小部件工作室")
    val studioNew get() = t("новый виджет", "new widget", "nuevo widget", "neues widget", "nouveau widget", "新建小部件")
    val studioEdit get() = t("виджет", "widget", "widget", "widget", "widget", "小部件")
    val tapAction get() = t("действие по тапу", "tap action", "acción al tocar", "tipp-aktion", "action au toucher", "点击操作")
    val defaultAction get() = t("по умолчанию", "default", "predeterminado", "standard", "par défaut", "默认")
    val refineWithAi get() = t("изменить через AI", "edit with AI", "editar con IA", "mit KI bearbeiten", "modifier avec IA", "用 AI 修改")
    val generateFromScratch get() = t("сгенерировать с нуля", "generate from scratch", "generar desde cero", "neu generieren", "générer de zéro", "从头生成")
}
